package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Point2;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.StaticWall;
import mindustry.world.meta.BuildVisibility;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * Cliff crusher (2x2, cliff_crusher.ase): turned to face a rock wall, it crushes the glumite veins in the wall tiles right
 * in front of it. {@link #RATE} glumite per second when both front tiles are glumite, half of it with one. Three crushing
 * teeth on the front slide into the body and back out in turn while it works. Sprites, all on one 64x84 canvas centred on
 * the block, front up: -tooth1..3 (under the body), -base (the body), -top, and cliff-crusher (the icon). Only the top and
 * the teeth turn with the block; the body is always drawn as it is.
 */
public class CliffCrusher extends Block {
   /** glumite per second with every front tile on glumite */
   static final float RATE = 0.7F;
   /** how far a tooth slides into the body, world units (8 sprite pixels) */
   static final float RETRACT = 2F;
   /** ticks for one in-and-out of a tooth */
   static final float CYCLE = 36F;

   public TextureRegion baseRegion, topRegion;
   public final TextureRegion[] teeth = new TextureRegion[3];

   public CliffCrusher(String name) {
      super(name);
      this.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{Items.silicon, 20, Items.lead, 30, AnomalyMod.ruby, 20}));
      this.size = 2;
      this.health = 320;
      this.solid = true;
      this.update = true;
      this.rotate = true;
      this.quickRotate = true;
      this.hasItems = true;
      this.itemCapacity = 10;
      // own looped crushing sound (sounds/cliff-crusher.ogg), plays while it works
      this.ambientSound = ModSounds.cliffCrusher();
      this.ambientSoundVolume = 0.08F;
      this.buildType = () -> new CliffCrusherBuild();
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.topRegion = Core.atlas.find(this.name + "-top");
      for (int i = 0; i < 3; i++) this.teeth[i] = Core.atlas.find(this.name + "-tooth" + (i + 1));
   }

   /** it gives the glumite out on every side, not only forward: conveyors along its sides bend towards it */
   @Override
   public boolean rotatedOutput(int x, int y) {
      return false;
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   @Override
   public void setStats() {
      super.setStats();
      this.stats.add(Stat.output, RATE, StatUnit.itemsSecond);
   }

   /** how many of the tiles right in front of a crusher at (x, y) facing `rotation` are glumite in a wall */
   int glumiteInFront(int x, int y, int rotation) {
      if (AnomalyMod.glumiteOre == null) return 0;
      int min = -(this.size - 1) / 2, max = min + this.size - 1;
      Point2 d = Geometry.d4(rotation);
      int count = 0;
      for (int i = min; i <= max; i++) {
         int tx = d.x != 0 ? x + (d.x > 0 ? max + 1 : min - 1) : x + i;
         int ty = d.y != 0 ? y + (d.y > 0 ? max + 1 : min - 1) : y + i;
         Tile t = Vars.world.tile(tx, ty);
         if (t != null && t.block() instanceof StaticWall && t.overlay() == AnomalyMod.glumiteOre) count++;
      }
      return count;
   }

   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      return this.glumiteInFront(tile.x, tile.y, rotation) > 0;
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      int n = this.glumiteInFront(x, y, rotation);
      this.drawPlaceText(n > 0 ? Core.bundle.format("anomalies.cliff-crusher.rate", Mathf.round(RATE * n / this.size * 100F) / 100F)
            : Core.bundle.get("anomalies.cliff-crusher.nowall"), x, y, n > 0);
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      // like the block: the body unturned, the teeth and the top turned
      float rot = plan.rotation * 90F - 90F;
      for (TextureRegion t : this.teeth) Draw.rect(t, plan.drawx(), plan.drawy(), rot);
      Draw.rect(this.baseRegion, plan.drawx(), plan.drawy());
      Draw.rect(this.topRegion, plan.drawx(), plan.drawy(), rot);
   }

   public class CliffCrusherBuild extends Building {
      public float progress, warmup, time;
      int front = -1;
      float recheck;

      @Override
      public void updateTile() {
         if ((this.recheck -= Time.delta) <= 0F || this.front < 0) {
            this.recheck = 60F;
            this.front = CliffCrusher.this.glumiteInFront(this.tile.x, this.tile.y, this.rotation);
         }
         boolean working = this.front > 0 && this.items.total() < CliffCrusher.this.itemCapacity && this.enabled;
         this.warmup = Mathf.approachDelta(this.warmup, working ? 1F : 0F, 0.025F);
         this.time += this.warmup * this.delta();
         if (working) {
            this.progress += this.delta() * RATE * this.front / CliffCrusher.this.size / 60F;
            if (this.progress >= 1F) {
               this.progress -= 1F;
               this.offload(AnomalyMod.glumite);
            }
            // crushed rock dust at the wall
            if (Mathf.chanceDelta(0.06 * this.warmup)) {
               Tmp.v1.trns(this.rotation * 90F, CliffCrusher.this.size * Vars.tilesize / 2F + 1F, Mathf.range(5F));
               Fx.pulverizeSmall.at(this.x + Tmp.v1.x, this.y + Tmp.v1.y, 0F, AnomalyMod.glumite.color);
            }
         }
         this.dumpOutputs();
      }

      void dumpOutputs() {
         if (this.items.has(AnomalyMod.glumite)) this.dump(AnomalyMod.glumite);
      }

      @Override
      public boolean shouldAmbientSound() {
         return this.warmup > 0.1F;
      }

      @Override
      public void onProximityUpdate() {
         super.onProximityUpdate();
         this.front = -1;
      }

      @Override
      public void draw() {
         float rot = this.rotation * 90F - 90F;
         // the teeth slide into the body (backwards) and out again, one after another
         for (int i = 0; i < 3; i++) {
            float phase = this.time / CYCLE * Mathf.PI2 + i * Mathf.PI2 / 3F;
            float in = (1F - Mathf.cos(phase)) / 2F * RETRACT * this.warmup;
            Tmp.v1.trns(this.rotation * 90F, -in);
            Draw.rect(CliffCrusher.this.teeth[i], this.x + Tmp.v1.x, this.y + Tmp.v1.y, rot);
         }
         // the body stays as drawn; only the top and the teeth turn with the block
         Draw.rect(CliffCrusher.this.baseRegion, this.x, this.y);
         Draw.rect(CliffCrusher.this.topRegion, this.x, this.y, rot);
      }

      @Override
      public void drawSelect() {
         super.drawSelect();
         // mark the wall tiles it crushes
         int min = -(CliffCrusher.this.size - 1) / 2, max = min + CliffCrusher.this.size - 1;
         Point2 d = Geometry.d4(this.rotation);
         for (int i = min; i <= max; i++) {
            int tx = d.x != 0 ? this.tile.x + (d.x > 0 ? max + 1 : min - 1) : this.tile.x + i;
            int ty = d.y != 0 ? this.tile.y + (d.y > 0 ? max + 1 : min - 1) : this.tile.y + i;
            Tile t = Vars.world.tile(tx, ty);
            if (t != null && t.overlay() == AnomalyMod.glumiteOre) {
               mindustry.graphics.Drawf.square(t.worldx(), t.worldy(), 3F, 45F, Pal.accent);
            }
         }
      }

      @Override
      public byte version() {
         return 1;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.f(this.progress);
         write.f(this.warmup);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision >= 1) {
            this.progress = read.f();
            this.warmup = read.f();
         }
      }
   }
}

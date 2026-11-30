package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.util.Eachable;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.world.Block;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;

/**
 * Cryofluid mixer, a 2x3 block: 2 quartz + 3 ruby per cycle, 3 water/second and 40 power/second -> 15 cryofluid/second.
 * The tank shows its water; while all the ingredients are in, the water in the tank slowly turns into cryofluid.
 *
 * Mindustry blocks are square, so (like New Horizon does it) the mixer itself is 2x2 and the third row is two
 * hidden "part" blocks: they are placed and removed with it, pass damage, items and liquids to it and output its
 * cryofluid to their own neighbours. The rotation picks the side of the third row (right, up, left, down).
 */
public class CryoMixer extends GenericCrafter {
   /** ticks for the tank colour to go fully from water to cryofluid */
   static final float MIX_TIME = 150.0F;
   /** offsets of the two part tiles from the mixer's origin tile (its bottom-left tile), by rotation */
   static final int[][][] PARTS = {
      {{2, 0}, {2, 1}},
      {{0, 2}, {1, 2}},
      {{-1, 0}, {-1, 1}},
      {{0, -1}, {1, -1}}
   };

   public TextureRegion legsRegion, tankRegion, liquidRegion, bodyRegion, glareRegion;
   public Part part;

   public CryoMixer(String name) {
      super(name);
      this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.titanium, 30, Items.lead, 20, Items.copper, 30}));
      this.size = 2;
      this.rotate = true;
      this.rotateDraw = false;
      this.drawArrow = false;
      this.health = 400;
      this.craftTime = 120.0F;
      this.itemCapacity = 10;
      this.liquidCapacity = 40.0F;
      this.hasItems = true;
      this.hasLiquids = true;
      this.hasPower = true;
      this.outputsLiquid = true;
      this.outputLiquid = new LiquidStack(Liquids.cryofluid, 15.0F / 60.0F);
      this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.quartz, 2, AnomalyMod.ruby, 3}));
      this.consumeLiquid(Liquids.water, 3.0F / 60.0F);
      this.consumePower(40.0F / 60.0F);
      this.buildType = () -> new CryoMixerBuild();
      this.part = new Part(name + "-part");
   }

   @Override
   public void load() {
      super.load();
      this.legsRegion = Core.atlas.find(this.name + "-legs");
      this.tankRegion = Core.atlas.find(this.name + "-tank");
      this.liquidRegion = Core.atlas.find(this.name + "-liquid");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      this.glareRegion = Core.atlas.find(this.name + "-glare");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   /** the sprite is drawn upright when the third row is on top; turned with the rotation otherwise */
   static float spriteAngle(int rotation) {
      return rotation * 90.0F - 90.0F;
   }

   /** the third row's tiles must be free too */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      if (!super.canPlaceOn(tile, team, rotation)) return false;
      for (int[] o : PARTS[Mathf.mod(rotation, 4)]) {
         if (!Build.validPlace(this.part, team, tile.x + o[0], tile.y + o[1], 0, false)) return false;
      }
      return true;
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      Draw.color(valid ? Pal.accent : Pal.remove);
      Lines.stroke(1.0F);
      for (int[] o : PARTS[Mathf.mod(rotation, 4)]) {
         Lines.square((x + o[0]) * Vars.tilesize, (y + o[1]) * Vars.tilesize, Vars.tilesize / 2.0F);
      }
      Draw.reset();
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      int r = Mathf.mod(plan.rotation, 4);
      Draw.rect(this.region, plan.drawx() + Geometry.d4x(r) * 4.0F, plan.drawy() + Geometry.d4y(r) * 4.0F, spriteAngle(r));
   }

   public class CryoMixerBuild extends GenericCrafterBuild {
      /** 0 = the tank holds plain water, 1 = it has all turned into cryofluid */
      public float mix;
      float partTimer;

      /** places the missing parts of the third row (after it is built, after loading, after the editor) */
      public void ensureParts() {
         for (int[] o : PARTS[Mathf.mod(this.rotation, 4)]) {
            Tile t = Vars.world.tile(this.tile.x + o[0], this.tile.y + o[1]);
            if (t == null) continue;
            if (t.build instanceof Part.PartBuild) {
               Part.PartBuild p = (Part.PartBuild)t.build;
               if (p.link == this.pos() || p.mixer() == null) p.attach(this);
               continue;
            }
            if (t.build == null && (t.block() == Blocks.air || t.block().alwaysReplace) && !t.solid()) {
               t.setBlock(CryoMixer.this.part, this.team, 0);
               if (t.build instanceof Part.PartBuild) ((Part.PartBuild)t.build).attach(this);
            }
         }
      }

      @Override
      public void placed() {
         super.placed();
         this.ensureParts();
      }

      @Override
      public void onRemoved() {
         super.onRemoved();
         for (int[] o : PARTS[Mathf.mod(this.rotation, 4)]) {
            Tile t = Vars.world.tile(this.tile.x + o[0], this.tile.y + o[1]);
            if (t != null && t.build instanceof Part.PartBuild && ((Part.PartBuild)t.build).link == this.pos()) t.setAir();
         }
      }

      @Override
      public boolean canPickup() {
         return false;
      }

      @Override
      public void updateTile() {
         super.updateTile();
         this.partTimer += Time.delta;
         if (this.partTimer >= 30.0F) {
            this.partTimer = 0.0F;
            this.ensureParts();
         }
         float water = this.liquids.get(Liquids.water), cryo = this.liquids.get(Liquids.cryofluid);
         // working (all ingredients and power in): the water turns into cryofluid; otherwise the colour follows what is left
         float target = this.efficiency > 0.0F ? 1.0F : (water + cryo > 0.01F ? cryo / (water + cryo) : 0.0F);
         this.mix = Mathf.approachDelta(this.mix, target, 1.0F / MIX_TIME);
      }

      @Override
      public void draw() {
         int r = Mathf.mod(this.rotation, 4);
         float cx = this.x + Geometry.d4x(r) * 4.0F, cy = this.y + Geometry.d4y(r) * 4.0F, ang = spriteAngle(r);
         float water = this.liquids.get(Liquids.water), cryo = this.liquids.get(Liquids.cryofluid);
         float fill = Mathf.clamp(Math.max(water, cryo) / CryoMixer.this.liquidCapacity * 2.0F);
         Draw.rect(CryoMixer.this.legsRegion, cx, cy, ang);
         Draw.rect(CryoMixer.this.tankRegion, cx, cy, ang);
         if (fill > 0.001F) {
            Draw.color(Tmp.c1.set(Liquids.water.color).lerp(Liquids.cryofluid.color, this.mix), fill * 0.9F);
            Draw.rect(CryoMixer.this.liquidRegion, cx, cy, ang);
            Draw.color();
         }
         Draw.rect(CryoMixer.this.bodyRegion, cx, cy, ang);
         Draw.rect(CryoMixer.this.glareRegion, cx, cy, ang);
         Draw.reset();
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.f(this.mix);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.mix = read.f();
      }
   }

   /** a hidden 1x1 tile of the mixer's third row */
   public static class Part extends Block {
      public Part(String name) {
         super(name);
         this.size = 1;
         this.health = 100;
         this.solid = true;
         this.update = true;
         this.destructible = true;
         this.breakable = false;
         this.rebuildable = false;
         this.hasItems = true;
         this.hasLiquids = true;
         this.liquidCapacity = 40.0F;
         this.itemCapacity = 10;
         this.buildVisibility = BuildVisibility.hidden;
         this.inEditor = false;
         this.squareSprite = false;
         this.buildType = () -> new PartBuild();
      }

      public class PartBuild extends Building {
         /** position of the mixer it belongs to */
         public int link = -1;
         CryoMixerBuild mixer;
         float orphan;

         void attach(CryoMixerBuild m) {
            this.link = m.pos();
            this.mixer = m;
            // one shared stock: what comes in through a part is the mixer's, and its cryofluid flows out of the parts
            this.items = m.items;
            this.liquids = m.liquids;
         }

         CryoMixerBuild mixer() {
            if (this.mixer == null || !this.mixer.isValid() || this.mixer.tile.build != this.mixer) {
               this.mixer = null;
               Building b = this.link == -1 ? null : Vars.world.build(this.link);
               if (b instanceof CryoMixerBuild) this.attach((CryoMixerBuild)b);
            }
            return this.mixer;
         }

         @Override
         public void updateTile() {
            CryoMixerBuild m = this.mixer();
            if (m == null) {
               // the mixer is gone: the part goes too
               this.orphan += Time.delta;
               if (this.orphan > 60.0F) {
                  Tile t = this.tile;
                  Core.app.post(() -> { if (t.build == this) t.setAir(); });
               }
               return;
            }
            this.orphan = 0.0F;
            this.dumpLiquid(Liquids.cryofluid, 2.0F);
         }

         @Override
         public void draw() {
            // the mixer draws the whole 2x3 sprite
         }

         @Override
         public void damage(float amount) {
            CryoMixerBuild m = this.mixer();
            if (m != null) m.damage(amount);
            else super.damage(amount);
         }

         @Override
         public boolean canPickup() {
            return false;
         }

         @Override
         public boolean acceptItem(Building source, Item item) {
            CryoMixerBuild m = this.mixer();
            return m != null && source != m && m.acceptItem(source, item);
         }

         @Override
         public void handleItem(Building source, Item item) {
            CryoMixerBuild m = this.mixer();
            if (m != null) m.handleItem(source, item);
         }

         @Override
         public boolean acceptLiquid(Building source, Liquid liquid) {
            CryoMixerBuild m = this.mixer();
            return m != null && source != m && m.acceptLiquid(source, liquid);
         }

         @Override
         public void handleLiquid(Building source, Liquid liquid, float amount) {
            CryoMixerBuild m = this.mixer();
            if (m != null) m.handleLiquid(source, liquid, amount);
         }

         @Override
         public Building getLiquidDestination(Building from, Liquid liquid) {
            CryoMixerBuild m = this.mixer();
            return m != null ? m : this;
         }

         @Override
         public void write(Writes write) {
            super.write(write);
            write.i(this.link);
         }

         @Override
         public void read(Reads read, byte revision) {
            super.read(read, revision);
            this.link = read.i();
         }
      }
   }
}

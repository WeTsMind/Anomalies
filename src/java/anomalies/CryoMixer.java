package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Interp;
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
import mindustry.graphics.Layer;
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

   /** centres of the legs (name-leg0..5, sprite layer 3) from the sprite centre, upright, in sprite pixels, +y up */
   static final float[] LEG_X = {-25.5F, 23.5F, -34.0F, 32.5F, -25.5F, 23.5F};
   static final float[] LEG_Y = {42.0F, 42.0F, 0.0F, 0.0F, -42.0F, -42.0F};
   /** folded legs sit this far out (fraction of the final offset): hidden under the body */
   static final float FOLDED = 0.45F;
   /** ticks the unfolding takes */
   static final float UNFOLD_TIME = 60.0F;

   public TextureRegion[] legRegions = new TextureRegion[6];
   public TextureRegion tankRegion, liquidRegion, bodyRegion, glareRegion;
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
      for (int i = 0; i < 6; i++) this.legRegions[i] = Core.atlas.find(this.name + "-leg" + i);
      this.tankRegion = Core.atlas.find(this.name + "-tank");
      this.liquidRegion = Core.atlas.find(this.name + "-liquid");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      this.glareRegion = Core.atlas.find(this.name + "-glare");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   /**
    * Only two positions: an odd rotation stands upright (third row on top, the sprite as drawn), an even one lies on
    * its side (third row on the right, the sprite turned and mirrored).
    */
   static boolean vertical(int rotation) {
      return Mathf.mod(rotation, 2) == 1;
   }

   static int[][] partsOf(int rotation) {
      return PARTS[vertical(rotation) ? 1 : 0];
   }

   /** centre of the whole 2x3 sprite: half a tile past the 2x2 centre, towards the third row */
   static float centerX(float x, int rotation) {
      return x + (vertical(rotation) ? 0.0F : 4.0F);
   }

   static float centerY(float y, int rotation) {
      return y + (vertical(rotation) ? 4.0F : 0.0F);
   }

   /** draws one sprite layer upright, or on its side: turned a quarter and mirrored horizontally */
   static void drawLayer(TextureRegion r, float x, float y, int rotation) {
      if (vertical(rotation)) {
         Draw.rect(r, x, y);
      } else {
         float w = r.width * Draw.scl * Draw.xscl, h = r.height * Draw.scl * Draw.yscl;
         Draw.rect(r, x, y, -w, h, -90.0F);
      }
   }

   /** the third row's tiles must be free too */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      if (!super.canPlaceOn(tile, team, rotation)) return false;
      for (int[] o : partsOf(rotation)) {
         if (!Build.validPlace(this.part, team, tile.x + o[0], tile.y + o[1], 0, false)) return false;
      }
      return true;
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      drawLayer(this.region, centerX(plan.drawx(), plan.rotation), centerY(plan.drawy(), plan.rotation), plan.rotation);
   }

   public class CryoMixerBuild extends GenericCrafterBuild {
      /** 0 = the tank holds plain water, 1 = it has all turned into cryofluid */
      public float mix;
      /** 0 = legs folded under the body, 1 = unfolded; a freshly built mixer starts at 0 */
      public float unfold;
      float partTimer;

      /** places the missing parts of the third row (after it is built, after loading, after the editor) */
      public void ensureParts() {
         for (int[] o : partsOf(this.rotation)) {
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
         for (int[] o : partsOf(this.rotation)) {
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
         this.unfold = Math.min(1.0F, this.unfold + Time.delta / UNFOLD_TIME);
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
         int r = this.rotation;
         float cx = centerX(this.x, r), cy = centerY(this.y, r);
         float water = this.liquids.get(Liquids.water), cryo = this.liquids.get(Liquids.cryofluid);
         float fill = Mathf.clamp(Math.max(water, cryo) / CryoMixer.this.liquidCapacity * 2.0F);
         // the legs slide out from under the body, with a small overshoot at the end
         float p = FOLDED + (1.0F - FOLDED) * Interp.swingOut.apply(Mathf.clamp(this.unfold));
         boolean up = vertical(r);
         // under every block (the neighbours too), above the floor
         float z = Draw.z();
         Draw.z(Layer.block - 0.1F);
         for (int i = 0; i < 6; i++) {
            TextureRegion lr = CryoMixer.this.legRegions[i];
            if (lr == null || !lr.found()) continue;
            // on its side the sprite is mirrored and turned a quarter clockwise: (x, y) -> (y, x)
            float lx = (up ? LEG_X[i] : LEG_Y[i]) / 4.0F * p, ly = (up ? LEG_Y[i] : LEG_X[i]) / 4.0F * p;
            drawLayer(lr, cx + lx, cy + ly, r);
         }
         Draw.z(z);
         drawLayer(CryoMixer.this.tankRegion, cx, cy, r);
         if (fill > 0.001F) {
            Draw.color(Tmp.c1.set(Liquids.water.color).lerp(Liquids.cryofluid.color, this.mix), fill * 0.9F);
            drawLayer(CryoMixer.this.liquidRegion, cx, cy, r);
            Draw.color();
         }
         drawLayer(CryoMixer.this.bodyRegion, cx, cy, r);
         drawLayer(CryoMixer.this.glareRegion, cx, cy, r);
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
         // a mixer loaded from a save stands with its legs already out
         this.unfold = 1.0F;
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

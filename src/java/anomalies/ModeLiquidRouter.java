package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.world.blocks.liquid.LiquidRouter;
import mindustry.world.meta.BuildVisibility;

/**
 * Liquid router ("жидкостный роутер") with five modes, switched by a left click (a tap) on it. The arrows show which way
 * the liquid goes on each side: an arrow pointing out of the block = it only gives liquid there, pointing in = it only
 * takes liquid there.
 *  0 - a plain liquid router (no arrows): takes and gives on every side;
 *  1 - "arrows in" (2 arrows out): gives only to the left and right, takes only from the front and back;
 *  2 - "arrows out" (2 arrows in): takes only from the left and right, gives only to the front and back;
 *  3 - "arrows in2" (3 arrows out): gives to the left, right and top, takes only from the bottom;
 *  4 - "arrows out2" (3 arrows in): takes from the left, right and top, gives only to the bottom.
 * Left, right, top and bottom are as drawn in the sprite, turned with the block's rotation (R when placing, or R while
 * hovering over a placed one).
 *
 * Sprites (liquid-router.aseprite): name-bottom (the dark middle), name (the frame), name-arrows-in, name-arrows-out,
 * name-arrows-in2, name-arrows-out2.
 */
public class ModeLiquidRouter extends LiquidRouter {
   public static final int MODES = 5;
   /** for each mode, the sides (bit per side relative to the rotation: 1 right, 2 top, 4 left, 8 bottom) that only give */
   static final int[] GIVE = {0, 1 | 4, 2 | 8, 1 | 2 | 4, 8};
   /** for each mode, the sides that only take */
   static final int[] TAKE = {0, 2 | 8, 1 | 4, 8, 1 | 2 | 4};
   static final String[] ARROWS = {null, "arrows-in", "arrows-out", "arrows-in2", "arrows-out2"};

   public final TextureRegion[] arrows = new TextureRegion[MODES];

   public ModeLiquidRouter(String name) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{
         AnomalyMod.quartzGlass, 2, Items.lead, 1}));
      this.liquidCapacity = 20.0F;
      // the dark middle of the sprite is 18 of 32 pixels: 7 pixels of frame on each side
      this.liquidPadding = 7.0F / 4.0F;
      this.underBullets = true;
      this.solid = false;
      this.rotate = true;
      this.quickRotate = true;
      this.saveConfig = true;
      // a tap on it switches the mode and is not used for anything else
      this.consumesTap = true;
      this.config(Integer.class, (ModeLiquidRouterBuild b, Integer v) -> b.mode = Math.floorMod(v, MODES));
   }

   @Override
   public void load() {
      super.load();
      for (int m = 0; m < MODES; m++) {
         this.arrows[m] = ARROWS[m] == null ? null : Core.atlas.find(this.name + "-" + ARROWS[m]);
      }
   }

   /** conduits next to it bend into it from any side (a rotated block would only be looked at from the front) */
   @Override
   public boolean rotatedOutput(int x, int y) {
      return false;
   }

   public class ModeLiquidRouterBuild extends LiquidRouterBuild {
      public int mode;

      /** the bit of the side that neighbour is on (relative to the rotation), 0 if it is not next to it */
      int sideBit(Building other) {
         int d = this.relativeToEdge(other.tile);
         if (d < 0) return 0;
         return 1 << Math.floorMod(d - this.rotation, 4);
      }

      boolean takesFrom(Building other) {
         return (GIVE[this.mode] & this.sideBit(other)) == 0;
      }

      boolean givesTo(Building other) {
         return (TAKE[this.mode] & this.sideBit(other)) == 0;
      }

      /** left click: the next mode */
      @Override
      public void tapped() {
         this.configure(Math.floorMod(this.mode + 1, MODES));
      }

      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         return (source == null || source == this || this.takesFrom(source)) && super.acceptLiquid(source, liquid);
      }

      @Override
      public void updateTile() {
         Liquid liquid = this.liquids.current();
         if (this.liquids.get(liquid) <= 0.0001F) return;
         // the game's dumpLiquid, but only towards the sides this mode gives to
         int dump = this.cdump;
         for (int i = 0; i < this.proximity.size; i++) {
            this.incrementDump(this.proximity.size);
            Building near = this.proximity.get((i + dump) % this.proximity.size);
            if (!this.givesTo(near)) continue;
            Building other = near.getLiquidDestination(this, liquid);
            if (other == null || !other.block.hasLiquids || other.liquids == null || !this.canDumpLiquid(other, liquid)) continue;
            if (!other.acceptLiquid(this, liquid)) continue;
            float ofract = other.liquids.get(liquid) / other.block.liquidCapacity;
            float fract = this.liquids.get(liquid) / ModeLiquidRouter.this.liquidCapacity;
            if (ofract < fract) this.transferLiquid(other, (fract - ofract) * ModeLiquidRouter.this.liquidCapacity / 2.0F, liquid);
         }
      }

      @Override
      public void draw() {
         super.draw();
         TextureRegion a = ModeLiquidRouter.this.arrows[this.mode];
         if (a != null && a.found()) Draw.rect(a, this.x, this.y, this.rotdeg());
      }

      @Override
      public Object config() {
         return this.mode;
      }

      @Override
      public byte version() {
         return 1;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.b(this.mode);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision >= 1) this.mode = Math.floorMod(read.b(), MODES);
      }
   }
}

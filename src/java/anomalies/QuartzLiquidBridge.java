package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.liquid.LiquidBlock;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.BuildVisibility;

/**
 * Quartz bridge conduit ("кварцевый мостовой трубопровод"): the quartz bridge conveyor for liquids. Links to any other
 * quartz bridge conduit within a circle of 6 tiles, at any angle, and carries liquid over anything in between (the same
 * as the vanilla bridge conduit does in a straight line).
 *
 * Sprites (WATERBRIDGE.ase): name-base (layer 1, the base), name-bottom (layer 3, the dark middle where the liquid shows),
 * name-top (layer 2, the ring), name (the icon, all three). The strip and its arrows are the quartz bridge conveyor's.
 */
public class QuartzLiquidBridge extends QuartzBridge {
   /** the dark middle is 18 of 32 pixels: 7 pixels of base on each side */
   static final float PADDING = 7.0F / 4.0F;

   public TextureRegion bottomRegion;

   public QuartzLiquidBridge(String name) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartzGlass, 2, Items.lead, 3}));
      this.hasItems = false;
      this.hasLiquids = true;
      this.outputsLiquid = true;
      this.canOverdrive = false;
      this.liquidCapacity = 20.0F;
      this.group = BlockGroup.liquids;
      this.buildType = () -> new QuartzLiquidBridgeBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      // the strip and the arrows are the same as the quartz bridge conveyor's
      this.bridgeRegion = Core.atlas.find("anomalies-quartz-bridge-conveyor-bridge");
      this.arrowRegion = Core.atlas.find("anomalies-quartz-bridge-conveyor-arrow");
   }

   public class QuartzLiquidBridgeBuild extends QuartzBridgeBuild {
      /** the same as the vanilla bridge conduit: moves the liquid to the linked bridge */
      @Override
      public void updateTransport(Building other) {
         if (this.warmup >= 0.25F) this.moved |= this.moveLiquid(other, this.liquids.current()) > 0.05F;
      }

      /** the end of the chain pours the liquid out to its neighbours (not back towards its bridges) */
      @Override
      public void doDump() {
         this.dumpLiquid(this.liquids.current(), 1.0F);
      }

      /** the dark middle, and the liquid in it */
      @Override
      protected void drawMiddle() {
         Draw.rect(QuartzLiquidBridge.this.bottomRegion, this.x, this.y);
         float amount = this.liquids.currentAmount() / QuartzLiquidBridge.this.liquidCapacity;
         if (amount > 0.001F) LiquidBlock.drawTiledFrames(1, this.x, this.y, PADDING, this.liquids.current(), amount);
      }
   }
}

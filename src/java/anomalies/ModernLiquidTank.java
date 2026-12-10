package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.liquid.LiquidRouter;
import mindustry.world.meta.BuildVisibility;

/**
 * Modernised liquid storage, gives the liquid out to all sides like the vanilla container and tank.
 * Sprites: -bottom (dark floor), the liquid is drawn over it, then the frame with the glass (main sprite).
 * - modernised liquid tank (WATER.ase): 2x2, 800 units, 20 quartz glass + 10 titanium
 * - modernised cistern (WATERBIG.ase): 3x3, 2000 units, 100 quartz glass + 30 titanium
 */
public class ModernLiquidTank extends LiquidRouter {
   public ModernLiquidTank(String name) {
      this(name, 2, 800.0F, 500, 5.0F, 20, 10);
   }

   /** @param windowPx distance of the glass window from the block edge, sprite pixels */
   public ModernLiquidTank(String name, int size, float capacity, int health, float windowPx, int glass, int titanium) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartzGlass, glass, Items.titanium, titanium}));
      this.size = size;
      this.solid = true;
      this.health = health;
      this.liquidCapacity = capacity;
      this.liquidPadding = windowPx / 4.0F;
   }
}

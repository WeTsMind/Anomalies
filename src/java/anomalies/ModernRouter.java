package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.distribution.DuctRouter;
import mindustry.world.meta.BuildVisibility;

/**
 * Modernized router ("модернизированный роутер"): works like the duct router. It has a direction (the arrow), never
 * sends items back the way they came, and can be set to an item: that item goes only forward, the rest to the sides.
 *
 * Sprites (mrouter.ase): name the base (dark middle and frame), name-top the arrow, drawn pointing right.
 */
public class ModernRouter extends DuctRouter {
   public ModernRouter(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.lead, 2, AnomalyMod.quartz, 1}));
      this.health = 90;
      // ticks per item, like the duct router
      this.speed = 4.0F;
   }
}

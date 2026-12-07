package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.distribution.Junction;
import mindustry.world.meta.BuildVisibility;

/**
 * Modernized junction ("модернизированный перекрёсток"): a cheap junction that lets items cross about three times
 * faster than the vanilla one.
 */
public class ModernJunction extends Junction {
   public ModernJunction(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 2}));
      // ticks an item spends crossing (vanilla 26)
      this.speed = 8.0F;
      this.capacity = 6;
      this.displayedSpeed = 30.0F;
   }
}

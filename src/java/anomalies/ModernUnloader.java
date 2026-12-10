package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.storage.Unloader;
import mindustry.world.meta.BuildVisibility;

/**
 * Modernised unloader (MODERNISEDIN.ase): works like the vanilla unloader (11 items per second, an item can be chosen),
 * but costs only 5 lead. The window in the middle (-center) is painted in the colour of the chosen item.
 */
public class ModernUnloader extends Unloader {
   public ModernUnloader(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 5}));
   }
}

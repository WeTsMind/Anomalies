package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.meta.BuildVisibility;

/** Core of the Cesar: a solid core that does not open, built and drawn like the Ophan core. */
public class CesarCore extends OphanCore {
   public CesarCore(String name) {
      super(name);
      this.health = 10000;
      this.itemCapacity = 8000;
      this.unitCapModifier = 16;
      this.requirements(Category.effect, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.copper, 3000, Items.lead, 2000, AnomalyMod.glumite, 2000, AnomalyMod.goldNugget, 1000, AnomalyMod.aquatium, 500}));
   }
}
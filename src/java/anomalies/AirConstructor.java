package anomalies;

import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.meta.BuildVisibility;

/**
 * Air unit constructor: a 3x3 unit factory that builds the mod's own flying units, 72 power units/second.
 * Sprites: air-constructor (the body), -out (the exit, turns with the block), -top (the roof over the unit): the ground constructor in blue.
 */
public class AirConstructor extends UnitFactory {
   public AirConstructor(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 120, Items.silicon, 80, AnomalyMod.glumite, 40));
      this.size = 3;
      this.health = 900;
      this.consumePower(1.2f);
   }

   /** takes over the recipes of the mod's units from the vanilla air factory; call when all of them are there */
   public void copyPlans() {
      if (!(Blocks.airFactory instanceof UnitFactory)) return;
      for (UnitPlan plan : ((UnitFactory)Blocks.airFactory).plans) {
         if (plan.unit != null && plan.unit.name.startsWith("anomalies-")) AnomalyModFixed.addPlan(this, plan.unit, plan.time, plan.requirements);
      }
   }
}

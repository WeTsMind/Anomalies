package anomalies;

import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.meta.BuildVisibility;

/**
 * Ground unit constructor: a 3x3 unit factory that builds the mod's own ground units, 72 power units/second.
 * Sprites: ground-constructor (the body), -out (the exit, turns with the block), -top (the roof over the unit).
 */
public class GroundConstructor extends UnitFactory {
   public GroundConstructor(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 120, Items.silicon, 80, AnomalyMod.glumite, 40));
      this.size = 3;
      this.health = 900;
      this.consumePower(1.2f);
   }

   /** takes over the recipes of the mod's units from the vanilla ground factory and adds the Lavanda; call when all of them are there */
   public void copyPlans() {
      if (!(Blocks.groundFactory instanceof UnitFactory)) return;
      for (UnitPlan plan : ((UnitFactory)Blocks.groundFactory).plans) {
         if (plan.unit != null && plan.unit.name.startsWith("anomalies-")) AnomalyModFixed.addPlan(this, plan.unit, plan.time, plan.requirements);
      }
      // the Lavanda is built only here
      if (AnomalyModFixed.lavanda != null) {
         AnomalyModFixed.addPlan(this, AnomalyModFixed.lavanda, 1200f, ItemStack.with(Items.silicon, 40, Items.lead, 30, AnomalyMod.ruby, 10));
      }
   }
}

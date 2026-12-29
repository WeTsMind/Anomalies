package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.meta.BuildVisibility;

/**
 * Unit upgrader: a 3x3 reconstructor that turns the mod's tier 1 units into tier 2, 180 power units/second, 10 seconds each
 * (the time and power of the vanilla Additive Reconstructor). Every upgrade costs the same as there, see AlloyUpgrade.
 * Sprites: unit-upgrader (the body), -in and -out (the openings, turn with the block), -top (the frame over the unit).
 */
public class UnitUpgrader extends Reconstructor {
   public UnitUpgrader(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 200, Items.silicon, 120, AnomalyMod.glumite, 60));
      this.size = 3;
      this.health = 900;
      this.constructTime = 600f;
      this.consumePower(3f);
      // what is taken depends on the unit inside
      this.consume(new AlloyUpgrade.AdditiveConsume(AlloyUpgrade.VANILLA_COST));
   }

   /** the upgrades of the mod's units; call when all the units are there */
   public void addUpgrades() {
      AlloyUpgrade.add(this, AlloyUpgrade.GOLDEN, AlloyUpgrade.ALLOY, AlloyUpgrade.alloyCost());
      AlloyUpgrade.add(this, AlloyUpgrade.CROCUS, AlloyUpgrade.GERANIUM, AlloyUpgrade.geraniumCost());
      AlloyUpgrade.add(this, AlloyUpgrade.LAVANDA, AlloyUpgrade.GVOZDIKA, AlloyUpgrade.VANILLA_COST);
   }
}

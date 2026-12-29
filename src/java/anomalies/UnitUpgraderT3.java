package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.meta.BuildVisibility;
import mindustry.world.meta.Stat;
import mindustry.world.meta.Stats;

/**
 * Heavy unit upgrader: a 5x5 reconstructor that turns the mod's tier 2 units into tier 3, 360 power units/second, 30 seconds each
 * (the time and power of the vanilla Multiplicative Reconstructor). Every upgrade costs the same as there, see AlloyUpgrade.
 * Sprites: unit-upgrader-t3 (the body), -in and -out (the openings, turn with the block), -top (the frame over the unit).
 */
public class UnitUpgraderT3 extends Reconstructor {
   public UnitUpgraderT3(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 500, Items.silicon, 300, Items.titanium, 250, AnomalyMod.glumite, 150, AnomalyMod.aquatium, 100));
      this.size = 5;
      this.health = 2500;
      this.constructTime = 1800f;
      this.consumePower(6f);
      // what is taken depends on the unit inside; the prices are listed in setStats
      this.consume(new AlloyUpgrade.AdditiveConsume(new ItemStack[0]) {
         @Override
         public void display(Stats stats) {
         }
      });
   }

   /** the upgrades of the mod's units; call when all the units are there */
   public void addUpgrades() {
      AlloyUpgrade.add(this, AlloyUpgrade.ALLOY, AlloyUpgrade.ARUX, AlloyUpgrade.aruxCost());
      AlloyUpgrade.add(this, AlloyUpgrade.GERANIUM, AlloyUpgrade.NESTOR, AlloyUpgrade.nestorCost());
      AlloyUpgrade.add(this, AlloyUpgrade.GVOZDIKA, AlloyUpgrade.FIALKA, AlloyUpgrade.fialkaCost());
   }

   @Override
   public void setStats() {
      super.setStats();
      // one line per upgrade: the new unit and its price
      this.stats.add(Stat.input, table -> {
         table.row();
         for (UnitType[] pair : this.upgrades) {
            ItemStack[] cost = AlloyUpgrade.multiCost(pair[1]);
            if (cost == null) continue;
            table.table(row -> {
               row.image(pair[1].uiIcon).size(32f).scaling(arc.util.Scaling.fit).padRight(8f);
               for (ItemStack stack : cost) row.add(AlloyUpgrade.icon(stack)).padRight(8f);
            }).left().padBottom(4f).row();
         }
      });
   }
}

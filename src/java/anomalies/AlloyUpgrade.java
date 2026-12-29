package anomalies;

import arc.scene.ui.Image;
import arc.scene.ui.layout.Table;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.ctype.ContentType;
import mindustry.ctype.MappableContent;
import mindustry.gen.Building;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.ui.ReqImage;
import mindustry.world.Block;
import mindustry.world.blocks.payloads.UnitPayload;
import mindustry.world.blocks.units.Reconstructor;
import mindustry.world.consumers.Consume;
import mindustry.world.consumers.ConsumeItems;
import java.lang.reflect.Field;

/**
 * Alloy is an upgrade of Golden Ratio in the regular (vanilla) Additive Reconstructor.
 * Upgrade cost: 20 ruby, 120 silicon, 50 titanium, 50 quartz.
 * Arux is an upgrade of Alloy in the Multiplicative Reconstructor.
 * Upgrade cost: 100 ruby, 200 silicon, 150 titanium, 35 quartz.
 * Geranium is an upgrade of Crocus in the regular (vanilla) Additive Reconstructor.
 * Upgrade cost: 100 silicon, 10 ruby, 30 graphite, 60 gold nuggets.
 * Gvozdika is an upgrade of Lavanda in the regular (vanilla) Additive Reconstructor, at the vanilla cost.
 * Nestor is an upgrade of Geranium in the Multiplicative Reconstructor.
 * Upgrade cost: 200 silicon, 150 titanium, 100 gold nuggets, 40 ruby.
 * Fialka is an upgrade of Gvozdika in the Multiplicative Reconstructor.
 * Upgrade cost: 200 silicon, 150 titanium, 80 aquatium, 60 ruby.
 * All other units keep the vanilla cost of their reconstructor.
 */
public class AlloyUpgrade {
   static final String GOLDEN = "anomalies-golden-ratio";
   static final String ALLOY = "anomalies-alloy";
   static final String ARUX = "anomalies-arux";
   static final String CROCUS = "anomalies-crocus";
   static final String GERANIUM = "anomalies-geranium";
   static final String LAVANDA = "anomalies-lavanda";
   static final String GVOZDIKA = "anomalies-gvozdika";
   static final String NESTOR = "anomalies-nestor";
   static final String FIALKA = "anomalies-fialka";

   public static ItemStack[] VANILLA_COST = ItemStack.with(new Object[]{Items.silicon, 40, Items.graphite, 40});
   public static ItemStack[] VANILLA_COST_MULTI = ItemStack.with(new Object[]{Items.silicon, 130, Items.titanium, 80, Items.metaglass, 40});
   static ItemStack[] alloyCost, aruxCost;

   /** Built on first use: ruby and quartz only exist once the mod content is created. */
   public static ItemStack[] alloyCost() {
      if (alloyCost == null) alloyCost = ItemStack.with(new Object[]{AnomalyMod.ruby, 20, Items.silicon, 120, Items.titanium, 50, AnomalyMod.quartz, 50});
      return alloyCost;
   }

   public static ItemStack[] aruxCost() {
      if (aruxCost == null) aruxCost = ItemStack.with(new Object[]{AnomalyMod.ruby, 100, Items.silicon, 200, Items.titanium, 150, AnomalyMod.quartz, 35});
      return aruxCost;
   }

   static ItemStack[] geraniumCost;

   /** Built on first use: the gold nugget item only exists once the mod content is created. */
   public static ItemStack[] geraniumCost() {
      if (geraniumCost == null) {
         geraniumCost = ItemStack.with(new Object[]{Items.silicon, 100, AnomalyMod.ruby, 10, Items.graphite, 30, AnomalyMod.goldNugget, 60});
      }
      return geraniumCost;
   }

   static ItemStack[] nestorCost, fialkaCost;

   public static ItemStack[] nestorCost() {
      if (nestorCost == null) nestorCost = ItemStack.with(new Object[]{Items.silicon, 200, Items.titanium, 150, AnomalyMod.goldNugget, 100, AnomalyMod.ruby, 40});
      return nestorCost;
   }

   public static ItemStack[] fialkaCost() {
      if (fialkaCost == null) fialkaCost = ItemStack.with(new Object[]{Items.silicon, 200, Items.titanium, 150, AnomalyMod.aquatium, 80, AnomalyMod.ruby, 60});
      return fialkaCost;
   }

   /** Runs BEFORE blocks are initialised (from loadContent): swaps the fixed item cost for one that depends on the unit inside. */
   public static void prepare() {
      swap(Blocks.additiveReconstructor, true);
      swap(Blocks.multiplicativeReconstructor, false);
   }

   @SuppressWarnings("unchecked")
   static void swap(Block block, boolean additive) {
      if (!(block instanceof Reconstructor)) {
         return;
      }
      try {
         Field field = Block.class.getDeclaredField("consumeBuilder");
         field.setAccessible(true);
         Seq<Consume> list = (Seq<Consume>)field.get(block);
         ItemStack[] vanilla = null;
         for (Consume c : list) {
            if (c instanceof ConsumeItems) {
               vanilla = ((ConsumeItems)c).items;
            }
         }
         if (vanilla != null) {
            if (additive) {
               VANILLA_COST = vanilla;
            } else {
               VANILLA_COST_MULTI = vanilla;
            }
         }
         list.removeAll(c -> c instanceof ConsumeItems);
         block.consume(new AdditiveConsume(additive ? VANILLA_COST : VANILLA_COST_MULTI));
      } catch (Throwable t) {
         Log.err(t);
      }
   }

   /** Runs AFTER the JSON content is loaded (from init): registers the upgrades and lets the reconstructors accept the extra items. */
   public static void register() {
      add(Blocks.additiveReconstructor, GOLDEN, ALLOY, alloyCost());
      add(Blocks.additiveReconstructor, CROCUS, GERANIUM, geraniumCost());
      add(Blocks.multiplicativeReconstructor, ALLOY, ARUX, aruxCost());
      add(Blocks.additiveReconstructor, LAVANDA, GVOZDIKA, VANILLA_COST);
      add(Blocks.multiplicativeReconstructor, GERANIUM, NESTOR, nestorCost());
      add(Blocks.multiplicativeReconstructor, GVOZDIKA, FIALKA, fialkaCost());
   }

   static void add(Block block, String from, String to, ItemStack[] cost) {
      try {
         if (!(block instanceof Reconstructor)) {
            return;
         }
         MappableContent g = Vars.content.getByName(ContentType.unit, from);
         MappableContent a = Vars.content.getByName(ContentType.unit, to);
         if (!(g instanceof UnitType) || !(a instanceof UnitType)) {
            return;
         }
         Reconstructor rec = (Reconstructor)block;
         boolean has = false;
         for (UnitType[] pair : rec.upgrades) {
            if (pair[0] == g) {
               has = true;
            }
         }
         if (!has) {
            rec.upgrades.add(new UnitType[]{(UnitType)g, (UnitType)a});
         }
         for (ItemStack stack : cost) {
            int id = stack.item.id;
            if (rec.itemFilter != null && id < rec.itemFilter.length) {
               rec.itemFilter[id] = true;
            }
            if (rec.capacities != null && id < rec.capacities.length) {
               rec.capacities[id] = Math.max(rec.capacities[id], stack.amount * 2);
            }
            rec.itemCapacity = Math.max(rec.itemCapacity, stack.amount * 2);
         }
      } catch (Throwable t) {
         Log.err(t);
      }
   }

   /** What the reconstructor needs right now: depends on the unit that sits inside it. */
   static ItemStack[] cost(Building build) {
      boolean additive = build.block == Blocks.additiveReconstructor || build.block instanceof UnitUpgrader;
      try {
         if (build instanceof Reconstructor.ReconstructorBuild) {
            Reconstructor.ReconstructorBuild rb = (Reconstructor.ReconstructorBuild)build;
            if (rb.payload instanceof UnitPayload) {
               UnitType type = ((UnitPayload)rb.payload).unit.type;
               // the payload is already the upgraded unit at the moment the upgrade finishes and the items are taken
               if (type != null) {
                  if (additive && (GOLDEN.equals(type.name) || ALLOY.equals(type.name))) {
                     return alloyCost();
                  }
                  if (additive && (CROCUS.equals(type.name) || GERANIUM.equals(type.name))) {
                     return geraniumCost();
                  }
                  if (!additive && multiCost(type) != null) {
                     return multiCost(type);
                  }
               }
            }
         }
      } catch (Throwable ignored) {
      }
      // the heavy unit upgrader takes only the mod's units, so it needs nothing while it is empty
      if (build.block instanceof UnitUpgraderT3) return NOTHING;
      return additive ? VANILLA_COST : VANILLA_COST_MULTI;
   }

   static final ItemStack[] NOTHING = new ItemStack[0];

   /** the price of a tier 3 upgrade, by the unit before or after it; null for units that are not the mod's */
   static ItemStack[] multiCost(UnitType type) {
      if (ALLOY.equals(type.name) || ARUX.equals(type.name)) return aruxCost();
      if (GERANIUM.equals(type.name) || NESTOR.equals(type.name)) return nestorCost();
      if (GVOZDIKA.equals(type.name) || FIALKA.equals(type.name)) return fialkaCost();
      return null;
   }

   static class AdditiveConsume extends ConsumeItems {
      AdditiveConsume(ItemStack[] vanilla) {
         super(vanilla);
      }

      @Override
      public void trigger(Building build) {
         for (ItemStack stack : cost(build)) {
            build.items.remove(stack);
         }
      }

      @Override
      public float efficiency(Building build) {
         return build.consumeTriggerValid() || build.items.has(cost(build)) ? 1.0F : 0.0F;
      }

      @Override
      public void build(Building build, Table table) {
         table.table(c -> {
            int i = 0;
            for (ItemStack stack : cost(build)) {
               c.add(new ReqImage(icon(stack), () -> build.items != null && build.items.has(stack.item, stack.amount))).padRight(8.0F).left();
               if (++i % 4 == 0) {
                  c.row();
               }
            }
         }).left();
      }
   }

   /** Item icon with the amount next to it (replacement for mindustry.ui.ItemImage). */
   static Table icon(ItemStack stack) {
      Table box = new Table();
      box.add(new Image(stack.item.uiIcon)).size(32.0F);
      box.add(String.valueOf(stack.amount)).padLeft(4.0F);
      return box;
   }
}

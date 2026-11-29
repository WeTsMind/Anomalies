package anomalies;

import arc.scene.ui.layout.Table;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.ui.MultiReqImage;
import mindustry.ui.ReqImage;
import mindustry.world.Block;
import mindustry.world.consumers.Consume;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatValues;
import mindustry.world.meta.Stats;

/** Consumes {@code amount} of any one of the given items, whichever the building has enough of (e.g. coal or carbonaceous chondrite). */
public class ConsumeItemEither extends Consume {
   public final Item[] items;
   public final int amount;

   public ConsumeItemEither(int amount, Item... items) {
      this.amount = amount;
      this.items = items;
   }

   @Override
   public void apply(Block block) {
      block.hasItems = true;
      block.acceptsItems = true;
      for (Item item : this.items) block.itemFilter[item.id] = true;
   }

   int need(Building build) {
      return Math.max(1, Math.round(this.amount * this.multiplier.get(build)));
   }

   Item available(Building build) {
      int n = this.need(build);
      for (Item item : this.items) {
         if (build.items.has(item, n)) return item;
      }
      return null;
   }

   @Override
   public void build(Building build, Table table) {
      MultiReqImage image = new MultiReqImage();
      for (Item item : this.items) {
         image.add(new ReqImage(item.uiIcon, () -> build.items != null && build.items.has(item, this.need(build))));
      }
      table.add(image).size(32.0F);
   }

   @Override
   public void trigger(Building build) {
      Item item = this.available(build);
      if (item != null) build.items.remove(item, this.need(build));
   }

   @Override
   public float efficiency(Building build) {
      return build.consumeTriggerValid() || this.available(build) != null ? 1.0F : 0.0F;
   }

   @Override
   public void display(Stats stats) {
      for (Item item : this.items) {
         stats.add(Stat.input, StatValues.items(stats.timePeriod, new ItemStack(item, this.amount)));
      }
   }
}

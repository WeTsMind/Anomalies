package anomalies;

import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.distribution.OverflowGate;
import mindustry.world.meta.BuildVisibility;

/**
 * Modernized overflow gate ("модернизированный избыточный затвор") and, inverted, the modernized underflow gate
 * ("модернизированный избыточный шлюз"): they keep nothing, an item is handed on the moment it arrives. The gate sends
 * it straight ahead and to the sides when the front is blocked; the inverted one sends it to the sides and straight
 * ahead when both sides are blocked.
 */
public class ModernOverflowGate extends OverflowGate {
   public ModernOverflowGate(String name, boolean invert) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.lead, 2, AnomalyMod.quartz, 2}));
      this.invert = invert;
      // no delay at all: the item passes through in the same tick it comes in
      this.speed = 0.0F;
      this.instantTransfer = true;
   }
}

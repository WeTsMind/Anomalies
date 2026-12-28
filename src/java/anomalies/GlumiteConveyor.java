package anomalies;

import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.distribution.Conveyor;
import mindustry.world.meta.BuildVisibility;

/**
 * Glumite conveyor: a vanilla conveyor of the mod's own ore, as fast as the titanium one.
 * <p>
 * Sprites: glumite-conveyor-SHAPE-FRAME, all with the way out to the right. Shapes: 0 straight, 1 turn (in from the top),
 * 2 in from the back and the bottom, 3 in from three sides, 4 in from the top and the bottom. Four frames each. glumite-conveyor is the icon in the build menu.
 */
public class GlumiteConveyor extends Conveyor {
   public GlumiteConveyor(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(AnomalyMod.glumite, 1, Items.lead, 1));
      Conveyor titanium = (Conveyor)Blocks.titaniumConveyor;
      this.speed = titanium.speed;
      this.displayedSpeed = titanium.displayedSpeed;
      this.health = 75;
   }
}
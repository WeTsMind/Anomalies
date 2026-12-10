package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.TextureRegion;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.liquid.Conduit;
import mindustry.world.meta.BuildVisibility;

/**
 * Quartz conduit ("кварцевая труба"): a plain conduit made of 1 quartz glass.
 *
 * Sprites (QUARTZCONDUIT.ase, frames 0..4 are the tops, frame 5 the dark bottom), in the vanilla conduit order:
 * name-top-0 straight, -top-1 a bend, -top-2 a T (back and one side), -top-3 a cross, -top-4 both sides without the back;
 * name-bottom-0..4 are all the same bottom.
 */
public class QuartzConduit extends Conduit {
   public QuartzConduit(String name) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartzGlass, 1}));
      this.health = 45;
      // the bottom sprite already has its own dark colour: do not darken it again
      this.botColor = Color.white;
   }

   @Override
   public void load() {
      super.load();
      for (int i = 0; i < 5; i++) {
         this.topRegions[i] = Core.atlas.find(this.name + "-top-" + i);
         this.botRegions[i] = Core.atlas.find(this.name + "-bottom-" + i);
      }
   }

   /** the icon: our own bottom and the straight top (the vanilla one uses the vanilla bottom) */
   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{Core.atlas.find(this.name + "-bottom-0"), Core.atlas.find(this.name + "-top-0")};
   }
}

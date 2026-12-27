package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.world.blocks.production.Incinerator;
import mindustry.world.meta.BuildVisibility;

/** Trash burner (melter.ase): a vanilla incinerator for items only, with a small flame in its dark window while it works. */
public class TrashBurner extends Incinerator {
   public TrashBurner(String name) {
      super(name);
      this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.graphite, 8}));
      this.size = 1;
      this.health = 90;
      this.hasLiquids = false;
      this.consumePower(10.0F / 60.0F);
      this.buildType = () -> new TrashBurnerBuild();
   }

   public class TrashBurnerBuild extends IncineratorBuild {
      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         return false;
      }

      @Override
      public void draw() {
         Draw.rect(this.block.region, this.x, this.y);
         this.drawTeamTop();
         if (this.heat <= 0.01F) return;
         // the window is 4 units across: the flame flickers inside it and grows as the burner heats up
         float flicker = Mathf.absin(Time.time + this.id * 7.0F, 6.0F, 0.2F);
         float alpha = (0.75F + Mathf.absin(Time.time, 8.0F, 0.25F)) * this.heat;
         Draw.color(TrashBurner.this.flameColor, alpha);
         Fill.circle(this.x, this.y, (1.55F + flicker) * this.heat);
         Draw.color(Color.white, this.heat);
         Fill.circle(this.x, this.y, (0.8F + flicker * 0.5F) * this.heat);
         Draw.reset();
      }
   }
}
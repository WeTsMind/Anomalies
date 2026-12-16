package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import mindustry.content.Items;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.power.Battery;
import mindustry.world.meta.BuildVisibility;

/**
 * Upgraded battery (1x1): stores 5000 power. The white light strip under the case (seen through its slits) changes colour with
 * the charge: red when empty, yellow at half, green when full. Sprites: modern-battery (icon), -base (case), -light (white strip).
 */
public class ModernBattery extends Battery {
   static final Color EMPTY = Color.valueOf("e0102a");
   static final Color HALF = Color.valueOf("ffd04a");
   static final Color FULL = Color.valueOf("6dff8c");
   static final Color tmp = new Color();

   public TextureRegion baseRegion;
   public TextureRegion lightRegion;

   public ModernBattery(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.ruby, 10, Items.copper, 20, Items.lead, 8}));
      this.size = 1;
      this.health = 80;
      this.consumePowerBuffered(5000F);
      this.baseExplosiveness = 1.5F;
      this.buildType = () -> new ModernBatteryBuild();
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.lightRegion = Core.atlas.find(this.name + "-light");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   /** Colour of the light strip for a charge of 0..1. */
   static Color chargeColor(float f) {
      return f < 0.5F ? tmp.set(EMPTY).lerp(HALF, f * 2F) : tmp.set(HALF).lerp(FULL, (f - 0.5F) * 2F);
   }

   public class ModernBatteryBuild extends BatteryBuild {
      @Override
      public void draw() {
         float charge = this.power == null ? 0F : this.power.status;
         Color c = chargeColor(charge);
         Draw.color(c);
         Draw.rect(lightRegion, this.x, this.y);
         Draw.color();
         Draw.rect(baseRegion, this.x, this.y);
         // a soft light in the charge colour, stronger the fuller the battery
         Drawf.light(this.x, this.y, 18F, c, 0.25F + 0.45F * charge);
      }
   }
}

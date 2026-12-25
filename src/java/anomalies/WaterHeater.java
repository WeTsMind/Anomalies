package anomalies;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.entities.units.BuildPlan;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.LiquidStack;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.production.AttributeCrafter;
import mindustry.world.meta.Attribute;
import mindustry.world.meta.BuildVisibility;

/**
 * Water heater: stands on ice, snowy ice or snow and, with power, melts it into water: 20 water/second at 100%.
 * The efficiency depends on how frozen the floor is: ice 340%, snowy ice 170%, snow 100% (for the whole 2x2).
 * Water shows in the hole of the body as the block fills, and the ring of heat glows red while it works (water heater.ase).
 */
public class WaterHeater extends AttributeCrafter {
   /** how frozen a floor is (per tile; a 2x2 block sums its 4 tiles) */
   public static Attribute frost;

   public TextureRegion baseRegion, waterRegion, topRegion, glintRegion, heatRegion;

   public WaterHeater(String name) {
      super(name);
      if (frost == null) {
         frost = Attribute.exists("anomalies-frost") ? Attribute.get("anomalies-frost") : Attribute.add("anomalies-frost");
         setFrost(Blocks.ice, 3.4F);
         setFrost(Blocks.iceSnow, 1.7F);
         setFrost(Blocks.snow, 1.0F);
      }
      this.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.copper, 30, Items.lead, 30, Items.graphite, 15, Items.silicon, 10}));
      this.size = 2;
      this.health = 300;
      this.attribute = frost;
      this.baseEfficiency = 0.0F;
      this.minEfficiency = 0.01F;
      this.boostScale = 1.0F;
      this.maxBoost = 10.0F;
      this.craftTime = 60.0F;
      this.hasItems = false;
      this.hasLiquids = true;
      this.hasPower = true;
      this.outputsLiquid = true;
      this.liquidCapacity = 60.0F;
      this.outputLiquid = new LiquidStack(Liquids.water, 20.0F / 60.0F);
      this.consumePower(1.0F);
      this.buildType = () -> new WaterHeaterBuild();
   }

   /** the floor gives `total` (1 = 100%) when the whole 2x2 stands on it */
   static void setFrost(mindustry.world.Block floor, float total) {
      if (floor instanceof Floor) ((Floor)floor).attributes.set(frost, total / 4.0F);
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.waterRegion = Core.atlas.find(this.name + "-water");
      this.topRegion = Core.atlas.find(this.name + "-top");
      this.glintRegion = Core.atlas.find(this.name + "-glint");
      this.heatRegion = Core.atlas.find(this.name + "-heat");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      Draw.rect(this.region, plan.drawx(), plan.drawy());
   }

   public class WaterHeaterBuild extends AttributeCrafterBuild {
      @Override
      public void draw() {
         float w = this.warmup;
         Draw.rect(WaterHeater.this.baseRegion, this.x, this.y);
         // water between the bottom part and the body: as see-through as the block is empty
         // (follows how much water is stored, not whether it works, so it stays when the block fills up)
         float fill = Mathf.clamp(this.liquids.get(Liquids.water) / WaterHeater.this.liquidCapacity);
         if (fill > 0.001F) {
            Draw.color(Liquids.water.color, fill);
            Draw.rect(WaterHeater.this.waterRegion, this.x, this.y);
            Draw.color();
         }
         Draw.rect(WaterHeater.this.topRegion, this.x, this.y);
         Draw.rect(WaterHeater.this.glintRegion, this.x, this.y);
         // the ring glows with the usual red heat: fades in with the warmup and pulses slowly
         if (w > 0.001F) {
            float glow = w * (0.65F + 0.35F * Mathf.absin(Time.time, 9.0F, 1.0F));
            float z = Draw.z();
            Draw.z(Layer.blockAdditive);
            Draw.blend(Blending.additive);
            Draw.color(1.0F, 0.22F, 0.22F, 0.8F * glow);
            Draw.rect(WaterHeater.this.heatRegion, this.x, this.y);
            Draw.blend();
            Draw.color();
            Draw.z(z);
            Drawf.light(this.x, this.y, 30.0F, Color.scarlet, 0.4F * glow);
         }
         Draw.reset();
      }
   }
}

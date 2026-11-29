package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Eachable;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.power.ThermalGenerator;
import mindustry.world.meta.Attribute;
import mindustry.world.meta.BuildVisibility;

/**
 * Geothermal power plant: a thermal generator (power by the heat of the floor under it, like the vanilla one) with
 * 110 power units/second at 100% heat. When it is built, its 8 legs (sprite layer 2) unfold out from under the body.
 */
public class GeothermalPlant extends ThermalGenerator {
   /** centres of the legs (name-leg0..7) from the block centre, in sprite pixels (32 per tile), +y up */
   static final float[] LEG_X = {-28.0F, 0.0F, 28.0F, -32.5F, 32.5F, -28.0F, 28.0F, 0.0F};
   static final float[] LEG_Y = {28.0F, 32.5F, 28.0F, 0.0F, 0.0F, -28.0F, -28.0F, -32.5F};
   /** folded legs sit this far out (fraction of the final offset): fully hidden under the body */
   static final float FOLDED = 0.45F;
   /** ticks the unfolding takes */
   static final float UNFOLD_TIME = 60.0F;

   public TextureRegion[] legRegions = new TextureRegion[8];
   public TextureRegion legsRegion;

   public GeothermalPlant(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.graphite, 20, Items.silicon, 20, AnomalyMod.quartz, 10, Items.copper, 30, Items.lead, 30}));
      this.size = 2;
      this.health = 320;
      this.powerProduction = 110.0F / 60.0F;
      this.attribute = Attribute.heat;
      this.generateEffect = Fx.redgeneratespark;
      this.effectChance = 0.011F;
      this.floating = true;
      this.ambientSound = Sounds.loopHum;
      this.ambientSoundVolume = 0.06F;
      this.buildType = () -> new PlantBuild();
   }

   @Override
   public void load() {
      super.load();
      for (int i = 0; i < 8; i++) this.legRegions[i] = Core.atlas.find(this.name + "-leg" + i);
      this.legsRegion = Core.atlas.find(this.name + "-legs");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.legsRegion, this.region};
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      Draw.rect(this.legsRegion, plan.drawx(), plan.drawy());
      Draw.rect(this.region, plan.drawx(), plan.drawy());
   }

   public class PlantBuild extends ThermalGeneratorBuild {
      /** 0 = legs folded under the body, 1 = unfolded; a freshly built plant starts at 0 */
      public float unfold;

      @Override
      public void updateTile() {
         super.updateTile();
         this.unfold = Math.min(1.0F, this.unfold + Time.delta / UNFOLD_TIME);
      }

      @Override
      public void draw() {
         // legs slide out from under the body, with a small overshoot at the end
         float p = FOLDED + (1.0F - FOLDED) * Interp.swingOut.apply(Mathf.clamp(this.unfold));
         float z = Draw.z();
         Draw.z(Layer.block - 0.1F);
         for (int i = 0; i < 8; i++) {
            TextureRegion r = GeothermalPlant.this.legRegions[i];
            if (r == null || !r.found()) continue;
            Draw.rect(r, this.x + LEG_X[i] / 4.0F * p, this.y + LEG_Y[i] / 4.0F * p);
         }
         Draw.z(z);
         Draw.rect(this.block.region, this.x, this.y);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         // a plant loaded from a save stands with its legs already out
         this.unfold = 1.0F;
      }
   }
}

package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Items;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.power.PowerGenerator;
import mindustry.world.meta.BuildVisibility;

/**
 * Wind turbine (егкишту.ase), 3x3: works on the wind of the wind gusts ({@link WindGust}). A flow counts when it blows
 * into the turbine along its centre line (the lane of a gust that runs through the centre tile and is stopped by the
 * turbine). One flow gives 100 power units/second; flows from 2 sides +20%, 3 sides +50%, 4 sides +70%.
 *
 * Sprite layers: name-bottom the floor, name-blade the propeller (drawn with Drawf.spinSprite like the vanilla drill
 * rotators, so the light on the blades stays in place and each blade changes colour as it turns), name-top the body.
 */
public class WindTurbine extends PowerGenerator {
   /** multiplier of the base output by the number of sides the wind comes from */
   static final float[] BONUS = {0.0F, 1.0F, 1.2F, 1.5F, 1.7F};
   /** degrees per tick at full speed with one flow */
   static final float SPIN = 6.0F;
   /** motion blur: copies trailing behind the blades and how far back they reach at full speed, degrees */
   static final int BLUR_COPIES = 5;
   static final float BLUR_SPREAD = 30.0F;

   public TextureRegion bottomRegion, topRegion, bladeRegion;

   public WindTurbine(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.copper, 30, Items.lead, 40, AnomalyMod.quartz, 10}));
      this.size = 3;
      this.health = 400;
      // 100/60 as a float times 60 rounds back to exactly 100
      this.powerProduction = 100.0F / 60.0F;
      this.buildType = () -> new WindTurbineBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      this.topRegion = Core.atlas.find(this.name + "-top");
      this.bladeRegion = Core.atlas.find(this.name + "-blade");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public class WindTurbineBuild extends GeneratorBuild {
      /** how far the propeller has turned, degrees */
      public float rotation;
      /** 0..1, the propeller speeds up and slows down smoothly */
      public float speed;

      @Override
      public void updateTile() {
         int flows = WindGust.flowsInto(this);
         float bonus = BONUS[Math.min(flows, 4)];
         this.speed = Mathf.approachDelta(this.speed, bonus, 0.01F);
         this.productionEfficiency = this.speed;
         this.rotation = (this.rotation + SPIN * this.speed * Time.delta) % 360.0F;
      }

      @Override
      public void draw() {
         WindTurbine b = WindTurbine.this;
         Draw.rect(b.bottomRegion, this.x, this.y);
         // motion blur: the faster it spins, the more the blades fade and smear into copies trailing behind them
         float blur = Mathf.clamp(this.speed);
         if (blur < 0.02F) {
            spin(b.bladeRegion, this.rotation, 1.0F);
         } else {
            float spread = BLUR_SPREAD * blur;
            for (int i = BLUR_COPIES; i >= 1; i--) {
               float t = i / (float)BLUR_COPIES;
               spin(b.bladeRegion, this.rotation - spread * t, 0.5F * blur * (1.0F - t * 0.8F));
            }
            spin(b.bladeRegion, this.rotation, 1.0F - 0.55F * blur);
         }
         Draw.color();
         Draw.rect(b.topRegion, this.x, this.y);
      }

      /** Drawf.spinSprite with an alpha: the sprite turned, cross-faded with itself turned 90 deg so the light stays put */
      void spin(TextureRegion region, float rot, float alpha) {
         float r = Mathf.mod(rot, 90.0F);
         Draw.alpha(alpha);
         Draw.rect(region, this.x, this.y, r);
         Draw.alpha(alpha * r / 90.0F);
         Draw.rect(region, this.x, this.y, r - 90.0F);
      }

      @Override
      public void write(arc.util.io.Writes write) {
         super.write(write);
         write.f(this.rotation);
         write.f(this.speed);
      }

      @Override
      public void read(arc.util.io.Reads read, byte revision) {
         super.read(read, revision);
         this.rotation = read.f();
         this.speed = read.f();
      }
   }
}

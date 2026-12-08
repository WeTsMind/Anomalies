package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.world.blocks.power.ConsumeGenerator;
import mindustry.world.meta.BuildVisibility;

/**
 * Fuel generator ("топливный генератор"), 2x2: burns 7 synthetic fuel a second for 115 power units/second and gives off
 * 25 carbon dioxide a second. It holds up to 100 units of carbon dioxide: when that fills up (nothing takes the gas
 * away) it explodes.
 *
 * Sprite layers (generator.ase): name-bottom the dark tank, name-stripe0..3 the orange stripes in the corner slots
 * (top-left, top-right, bottom-left, bottom-right), name-top the body with its window and slots. While it works the
 * stripes slide from the front of their slots into the block and back, one after another; the fuel in the tank shows
 * through the window, between the stripes and the body.
 */
public class FuelGenerator extends ConsumeGenerator {
   /** centres of the stripes from the sprite centre, sprite pixels (4 = 1 world unit), +y up */
   static final float[] STRIPE_X = {-22.5F, 22.5F, -22.5F, 22.5F};
   static final float[] STRIPE_Y = {22.5F, 22.5F, -22.5F, -22.5F};
   /**
    * How far (sprite pixels, per axis) a stripe slides along its slot into the block and back: at rest the window
    * shows its inner end, slid in by 3 pixels it shows its outer end (checked against the window in the top sprite).
    */
   static final float TRAVEL = 3.0F;
   /** how much the fuel hides the tank at most */
   static final float LIQUID_ALPHA = 0.85F;
   /** the window in the body that shows the fuel, world units (sprite pixels 14..49) */
   static final float WINDOW = 9.0F;

   public final Liquid fuel;
   public TextureRegion bottomRegion, topRegion;
   public TextureRegion[] stripeRegions = new TextureRegion[4];

   public FuelGenerator(String name, Liquid fuel, Liquid exhaust) {
      super(name);
      this.fuel = fuel;
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
         AnomalyMod.quartzGlass, 30, Items.silicon, 30, Items.lead, 30, Items.copper, 20}));
      this.size = 2;
      this.health = 400;
      this.powerProduction = 115.0F / 60.0F;
      this.consumeLiquid(fuel, 7.0F / 60.0F);
      this.hasLiquids = true;
      this.outputsLiquid = true;
      this.liquidCapacity = 100.0F;
      this.outputLiquid = new LiquidStack(exhaust, 25.0F / 60.0F);
      // the gas has nowhere to go and fills it up: it blows up
      this.explodeOnFull = true;
      this.explosionRadius = 4;
      this.explosionDamage = 350;
      this.explosionShake = 4.0F;
      this.explosionShakeDuration = 12.0F;
      // a pressure burst of the gas, not a reactor blast
      this.explodeEffect = PressureBurst.of(4 * 8.0F);
      this.warmupSpeed = 1.0F / 60.0F;
      this.generateEffect = Fx.none;
      this.ambientSound = Sounds.loopMachine;
      this.ambientSoundVolume = 0.05F;
      this.buildType = () -> new FuelGeneratorBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      this.topRegion = Core.atlas.find(this.name + "-top");
      for (int i = 0; i < 4; i++) this.stripeRegions[i] = Core.atlas.find(this.name + "-stripe" + i);
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public class FuelGeneratorBuild extends ConsumeGeneratorBuild {
      /** phase of the stripes */
      public float beat;

      @Override
      public void updateTile() {
         super.updateTile();
         this.beat += Time.delta * this.warmup;
      }

      @Override
      public void draw() {
         FuelGenerator b = FuelGenerator.this;
         Draw.rect(b.bottomRegion, this.x, this.y);
         // the fuel lies under the orange stripes: bottom, fuel, stripes, top
         float fill = Mathf.clamp(this.liquids.get(b.fuel) / b.liquidCapacity * 4.0F);
         if (fill > 0.001F) {
            // the moving liquid texture of the vanilla tanks, stretched over the window (36 sprite pixels = 9 units)
            TextureRegion frame = Vars.renderer.getFluidFrames()[0][Liquids.water.getAnimationFrame()];
            Draw.color(b.fuel.color, fill * LIQUID_ALPHA * b.fuel.color.a);
            Draw.rect(frame, this.x, this.y, WINDOW, WINDOW);
            Draw.color();
         }
         // each stripe slides along its slot into the block and back, a quarter beat after the last
         for (int i = 0; i < 4; i++) {
            float s = (1.0F - Mathf.cos(this.beat / 8.0F - i * Mathf.PI / 2.0F)) / 2.0F;
            float d = s * TRAVEL / 4.0F;
            float sx = STRIPE_X[i] / 4.0F, sy = STRIPE_Y[i] / 4.0F;
            Draw.rect(b.stripeRegions[i], this.x + sx - Math.signum(sx) * d, this.y + sy - Math.signum(sy) * d);
         }
         Draw.rect(b.topRegion, this.x, this.y);
         if (this.warmup > 0.001F) Drawf.light(this.x, this.y, 26.0F, Color.orange, 0.3F * this.warmup);
         Draw.reset();
      }
   }
}

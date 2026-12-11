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
 * Fuel generator ("топливный генератор"), 2x2: burns 7 synthetic fuel a second for 430 power units/second and gives off
 * 25 carbon dioxide a second. It holds up to 100 units of carbon dioxide: when that fills up (nothing takes the gas
 * away) it explodes.
 *
 * Sprite layers (generator.ase): name-bottom the dark tank, name-stripe0..3 the orange stripes in the corner slots
 * (top-left, top-right, bottom-left, bottom-right), name-top the body with its window and slots. While it works the
 * stripes slide from the front of their slots into the block and back, one after another; the fuel in the tank shows
 * through the window, between the stripes and the body.
 *
 * The huge fuel generator ("огромный топливный генератор", hugegenerator.ase), 3x3: the same, but 30 synthetic fuel a
 * second for 1200 power units/second and 100 carbon dioxide a second; eight stripes (four along the sides, four in the
 * corners) go round one after another.
 */
public class FuelGenerator extends ConsumeGenerator {
   /** centres of the stripes from the sprite centre, sprite pixels (4 = 1 world unit), +y up */
   static final float[] STRIPE_X = {-22.5F, 22.5F, -22.5F, 22.5F};
   static final float[] STRIPE_Y = {22.5F, 22.5F, -22.5F, -22.5F};
   /** the huge one: stripes in the order they go round (clockwise from the top), sprite indexes and centres */
   static final int[] HUGE_ORDER = {0, 2, 4, 7, 5, 6, 3, 1};
   static final float[] HUGE_X = {0.0F, -30.0F, 30.0F, -33.0F, 33.0F, 0.0F, -30.0F, 30.0F};
   static final float[] HUGE_Y = {33.0F, 30.0F, 30.0F, 0.0F, 0.0F, -33.0F, -30.0F, -30.0F};
   /**
    * How far (sprite pixels, per axis) a stripe slides along its slot into the block and back: at rest the window
    * shows its inner end, slid in by 3 pixels it shows its outer end (checked against the window in the top sprite).
    */
   static final float TRAVEL = 3.0F;
   /**
    * The huge one: the stroke along the slot, sprite pixels per axis: a quarter of the slot (side slots are 19 px long,
    * the corner ones 14 diagonal steps), chosen by the user. The part of a stripe that goes in under the body is cut off, so it never shows in
    * the fuel window; the outer end of the slot empties.
    */
   static final int HUGE_TRAVEL_SIDE = 5, HUGE_TRAVEL_CORNER = 4;
   static final TextureRegion cut = new TextureRegion();
   /** how much the fuel hides the tank at most */
   static final float LIQUID_ALPHA = 0.85F;

   public final Liquid fuel;
   public final boolean huge;
   /** the window in the body that shows the fuel, world units (small: sprite pixels 14..49; huge: 28..67) */
   public float window = 9.0F;
   public float[] stripeX = STRIPE_X, stripeY = STRIPE_Y;
   public TextureRegion bottomRegion, topRegion;
   public TextureRegion[] stripeRegions;

   public FuelGenerator(String name, Liquid fuel, Liquid exhaust) {
      this(name, fuel, exhaust, false);
   }

   public FuelGenerator(String name, Liquid fuel, Liquid exhaust, boolean huge) {
      super(name);
      this.fuel = fuel;
      this.huge = huge;
      if (huge) {
         this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
            AnomalyMod.quartzGlass, 40, AnomalyMod.ruby, 30, Items.titanium, 60, Items.silicon, 60, AnomalyMod.goldNugget, 50}));
         this.size = 3;
         this.health = 900;
         this.powerProduction = 1200.0F / 60.0F;
         this.consumeLiquid(fuel, 30.0F / 60.0F);
         this.liquidCapacity = 300.0F;
         this.outputLiquid = new LiquidStack(exhaust, 100.0F / 60.0F);
         this.explosionRadius = 6;
         this.explosionDamage = 700;
         this.explodeEffect = PressureBurst.of(6 * 8.0F);
         this.window = 10.0F;
         this.stripeX = HUGE_X;
         this.stripeY = HUGE_Y;
      } else {
         this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
            AnomalyMod.quartzGlass, 30, Items.silicon, 30, Items.lead, 30, Items.copper, 20}));
         this.size = 2;
         this.health = 400;
         this.powerProduction = 430.0F / 60.0F;
         this.consumeLiquid(fuel, 7.0F / 60.0F);
         this.liquidCapacity = 100.0F;
         this.outputLiquid = new LiquidStack(exhaust, 25.0F / 60.0F);
         this.explosionRadius = 4;
         this.explosionDamage = 350;
         // a pressure burst of the gas, not a reactor blast
         this.explodeEffect = PressureBurst.of(4 * 8.0F);
      }
      this.stripeRegions = new TextureRegion[this.stripeX.length];
      this.hasLiquids = true;
      this.outputsLiquid = true;
      // the gas has nowhere to go and fills it up: it blows up
      this.explodeOnFull = true;
      this.explosionShake = 4.0F;
      this.explosionShakeDuration = 12.0F;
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
      for (int i = 0; i < this.stripeRegions.length; i++) this.stripeRegions[i] = Core.atlas.find(this.name + "-stripe" + i);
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
            // the moving liquid texture of the vanilla tanks, stretched over the window
            TextureRegion frame = Vars.renderer.getFluidFrames()[0][Liquids.water.getAnimationFrame()];
            Draw.color(b.fuel.color, fill * LIQUID_ALPHA * b.fuel.color.a);
            Draw.rect(frame, this.x, this.y, b.window, b.window);
            Draw.color();
         }
         // each stripe slides along its slot into the block and back, one after another
         int n = b.stripeRegions.length;
         for (int k = 0; k < n; k++) {
            int i = b.huge ? HUGE_ORDER[k] : k;
            float s = (1.0F - Mathf.cos(this.beat / 8.0F - k * Mathf.PI * 2.0F / n)) / 2.0F;
            float sx = b.stripeX[i] / 4.0F, sy = b.stripeY[i] / 4.0F;
            if (b.huge) {
               // swings from the rest position in by the stroke, back, out by the stroke and back: q > 0 in, q < 0 out.
               // The pixels that would leave the stripe's box (its inner end going in, its outer end going out) are cut off
               TextureRegion r = b.stripeRegions[i];
               float wave = Mathf.sin(this.beat / 8.0F - k * Mathf.PI * 2.0F / n);
               int q = Math.round(wave * (sx == 0.0F || sy == 0.0F ? HUGE_TRAVEL_SIDE : HUGE_TRAVEL_CORNER));
               int p = Math.abs(q);
               int w = r.width, h = r.height;
               // the cut side: going in, the inner side (towards the centre); going out, the outer side
               boolean cutLeft = q > 0 ? sx > 0.0F : sx < 0.0F;
               boolean cutTop = q > 0 ? sy < 0.0F : sy > 0.0F;
               int cx = sx != 0.0F && cutLeft ? p : 0, cw = sx != 0.0F ? w - p : w;
               int cy = sy != 0.0F && cutTop ? p : 0, ch = sy != 0.0F ? h - p : h;
               if (cw <= 0 || ch <= 0) continue;
               cut.set(r, cx, cy, cw, ch);
               float half = q / 2.0F / 4.0F;
               Draw.rect(cut, this.x + sx - Math.signum(sx) * half, this.y + sy - Math.signum(sy) * half, cw / 4.0F, ch / 4.0F);
            } else {
               float d = s * TRAVEL / 4.0F;
               Draw.rect(b.stripeRegions[i], this.x + sx - Math.signum(sx) * d, this.y + sy - Math.signum(sy) * d);
            }
         }
         Draw.rect(b.topRegion, this.x, this.y);
         if (this.warmup > 0.001F) Drawf.light(this.x, this.y, b.huge ? 38.0F : 26.0F, Color.orange, 0.3F * this.warmup);
         Draw.reset();
      }
   }
}

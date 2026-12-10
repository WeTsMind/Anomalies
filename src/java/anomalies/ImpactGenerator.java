package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.content.Items;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Tile;
import mindustry.world.blocks.power.ConsumeGenerator;
import mindustry.world.meta.BuildVisibility;

/**
 * Impact generator, a 2x1 block: burns 1 carbonaceous chondrite a second and makes 86 power units/second, giving off 10 carbon dioxide a second. While it works the three orange strikers (sprite layer 2)
 * move back and forth along their slots, between the back (layer 3) and the body (layer 1), each a third of a beat apart.
 *
 * Like the other non-square blocks: the generator itself is one tile and the second tile is a hidden part (MultiPart).
 * Two positions: an even rotation lies as drawn (horizontal), an odd one stands upright (the sprite turned and mirrored).
 */
public class ImpactGenerator extends ConsumeGenerator {
   /** offset of the second tile from the generator's tile: lying, standing */
   static final int[][][] PARTS = {
      {{1, 0}},
      {{0, 1}}
   };
   /**
    * how far the strikers travel along the slots, in sprite pixels: at rest the red bottom hides under the body below
    * the slot, at the far end the orange tip hides under the body above it
    */
   static final float TRAVEL = 12.0F;

   public TextureRegion backRegion, bodyRegion;
   public TextureRegion[] dotRegions = new TextureRegion[3];
   public MultiPart part;

   public ImpactGenerator(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
         AnomalyMod.quartz, 40, Items.lead, 50, Items.copper, 40}));
      this.size = 1;
      this.health = 160;
      this.rotate = true;
      this.rotateDraw = false;
      this.drawArrow = false;
      this.powerProduction = 86.0F / 60.0F;
      // one chondrite lasts a second
      this.consumeItem(AnomalyMod.chondrite);
      this.itemDuration = 60.0F;
      this.warmupSpeed = 1.0F / 60.0F;
      this.generateEffect = mindustry.content.Fx.none;
      // by-product: 10 carbon dioxide a second while it works, pushed out to the neighbours (of both tiles)
      this.hasLiquids = true;
      this.outputsLiquid = true;
      this.liquidCapacity = 50.0F;
      // holds up to 50 carbon dioxide: when nothing takes the gas away and it fills up, the generator blows up
      this.explodeOnFull = true;
      this.explosionRadius = 3;
      this.explosionDamage = 200;
      this.explosionShake = 3.0F;
      this.explosionShakeDuration = 10.0F;
      // a pressure burst of the gas, not a reactor blast
      this.explodeEffect = PressureBurst.of(3 * 8.0F);
      this.outputLiquid = new mindustry.type.LiquidStack(AnomalyMod.carbonDioxide, 10.0F / 60.0F);
      this.buildType = () -> new ImpactGeneratorBuild();
      this.part = new MultiPart(name + "-part").owner(this);
   }

   /**
    * the rotation only turns the sprite, the liquid goes out on every side: conduits next to it bend into it like into
    * any tank (for a rotating block they would only join the side it faces)
    */
   @Override
   public boolean rotatedOutput(int x, int y) {
      return false;
   }

   @Override
   public void load() {
      super.load();
      this.backRegion = Core.atlas.find(this.name + "-back");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      for (int i = 0; i < 3; i++) this.dotRegions[i] = Core.atlas.find(this.name + "-dot" + i);
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   static boolean upright(int rotation) {
      return Mathf.mod(rotation, 2) == 1;
   }

   static int[][] partsOf(int rotation) {
      return PARTS[upright(rotation) ? 1 : 0];
   }

   /** centre of the whole 2x1 sprite: half a tile past the generator's tile, towards the part */
   static float centerX(float x, int rotation) {
      return x + (upright(rotation) ? 0.0F : 4.0F);
   }

   static float centerY(float y, int rotation) {
      return y + (upright(rotation) ? 4.0F : 0.0F);
   }

   /** draws one sprite layer as drawn (lying), or standing: turned a quarter and mirrored, (x, y) -> (y, x) */
   static void drawLayer(TextureRegion r, float x, float y, int rotation) {
      if (!upright(rotation)) {
         Draw.rect(r, x, y);
      } else {
         float w = r.width * Draw.scl * Draw.xscl, h = r.height * Draw.scl * Draw.yscl;
         Draw.rect(r, x, y, -w, h, -90.0F);
      }
   }

   /** the second tile must be free too */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      return super.canPlaceOn(tile, team, rotation) && this.part.canPlaceParts(tile, team, partsOf(rotation));
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      drawLayer(this.region, centerX(plan.drawx(), plan.rotation), centerY(plan.drawy(), plan.rotation), plan.rotation);
   }

   public class ImpactGeneratorBuild extends ConsumeGeneratorBuild {
      /** phase of the strikers' beat */
      public float beat;
      float partTimer;

      @Override
      public void placed() {
         super.placed();
         ImpactGenerator.this.part.ensureParts(this, partsOf(this.rotation));
      }

      @Override
      public void onRemoved() {
         super.onRemoved();
         MultiPart.removeParts(this, partsOf(this.rotation));
      }

      @Override
      public boolean canPickup() {
         return false;
      }

      @Override
      public void updateTile() {
         super.updateTile();
         // warmup (0 = still, 1 = full speed) follows the fuel: it runs while it has chondrite
         this.beat += Time.delta * this.warmup;
         this.partTimer += Time.delta;
         if (this.partTimer >= 30.0F) {
            this.partTimer = 0.0F;
            ImpactGenerator.this.part.ensureParts(this, partsOf(this.rotation));
         }
      }

      @Override
      public void draw() {
         int r = this.rotation;
         boolean up = upright(r);
         float cx = centerX(this.x, r), cy = centerY(this.y, r);
         drawLayer(ImpactGenerator.this.backRegion, cx, cy, r);
         // the strikers slide along their slots (up in the sprite), each a third of a beat after the previous one
         for (int i = 0; i < 3; i++) {
            float s = (1.0F - Mathf.cos(this.beat / 6.0F - i * Mathf.PI2 / 3.0F)) / 2.0F;
            float d = s * TRAVEL / 4.0F;
            drawLayer(ImpactGenerator.this.dotRegions[i], cx + (up ? d : 0.0F), cy + (up ? 0.0F : d), r);
         }
         drawLayer(ImpactGenerator.this.bodyRegion, cx, cy, r);
         if (this.warmup > 0.001F) Drawf.light(cx, cy, 22.0F, Color.orange, 0.3F * this.warmup);
         Draw.reset();
      }
   }
}

package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Eachable;
import arc.util.Time;
import arc.util.io.Reads;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Tile;
import mindustry.world.blocks.power.SolarGenerator;
import mindustry.world.meta.BuildVisibility;

/**
 * A solar panel of the mod with four corner legs (name-leg0..3: top-left, top-right, bottom-left, bottom-right) under the
 * body (name-body). The legs always lie under other blocks; a freshly built panel unfolds them one after another from
 * under the body. Makes its power in full light, less at night and in the dark, like every solar panel.
 *
 * The large one is 4x2: like the other non-square blocks the panel itself is 2x2 and the other half is four hidden parts
 * (MultiPart). Two positions: an even rotation lies as drawn (horizontal), an odd one stands upright (the sprite turned
 * and mirrored, (x, y) -> (y, x)).
 */
public class LargeSolarPanel extends SolarGenerator {
   /** offsets of the part tiles from the panel's origin tile (its bottom-left tile): lying, standing */
   static final int[][][] PARTS = {
      {{2, 0}, {2, 1}, {3, 0}, {3, 1}},
      {{0, 2}, {1, 2}, {0, 3}, {1, 3}}
   };
   /** folded legs sit this far out (fraction of the final offset): hidden under the body */
   static final float FOLDED = 0.45F;
   /** ticks one leg needs to unfold, and the delay between neighbouring legs */
   static final float UNFOLD_TIME = 40.0F, LEG_DELAY = 8.0F;

   /** 4x2 with parts and two positions, or a plain square panel */
   public final boolean large;
   /** centres of the legs from the sprite centre, as drawn (lying), in sprite pixels (4 = 1 world unit), +y up */
   public float[] legX, legY;
   public TextureRegion bodyRegion;
   public TextureRegion[] legRegions = new TextureRegion[4];
   public MultiPart part;

   public LargeSolarPanel(String name, boolean large) {
      super(name);
      this.large = large;
      this.size = 2;
      this.buildVisibility = BuildVisibility.shown;
      this.category = Category.power;
      this.buildType = () -> new LargeSolarBuild();
      if (large) {
         this.rotate = true;
         this.rotateDraw = false;
         this.drawArrow = false;
         this.part = new MultiPart(name + "-part").owner(this);
      }
   }

   @Override
   public void load() {
      super.load();
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      for (int i = 0; i < 4; i++) this.legRegions[i] = Core.atlas.find(this.name + "-leg" + i);
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   boolean upright(int rotation) {
      return this.large && Mathf.mod(rotation, 2) == 1;
   }

   int[][] partsOf(int rotation) {
      return PARTS[this.upright(rotation) ? 1 : 0];
   }

   /** centre of the whole sprite: for the large one a tile past the 2x2 centre, towards the parts */
   float centerX(float x, int rotation) {
      return x + (!this.large || this.upright(rotation) ? 0.0F : 8.0F);
   }

   float centerY(float y, int rotation) {
      return y + (this.large && this.upright(rotation) ? 8.0F : 0.0F);
   }

   /** draws one sprite layer as drawn (lying), or standing: turned a quarter and mirrored, (x, y) -> (y, x) */
   void drawLayer(TextureRegion r, float x, float y, int rotation) {
      if (!this.upright(rotation)) {
         Draw.rect(r, x, y);
      } else {
         float w = r.width * Draw.scl * Draw.xscl, h = r.height * Draw.scl * Draw.yscl;
         Draw.rect(r, x, y, -w, h, -90.0F);
      }
   }

   /** the other half must be free too */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      return super.canPlaceOn(tile, team, rotation) && (!this.large || this.part.canPlaceParts(tile, team, this.partsOf(rotation)));
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      this.drawLayer(this.region, this.centerX(plan.drawx(), plan.rotation), this.centerY(plan.drawy(), plan.rotation), plan.rotation);
   }

   public class LargeSolarBuild extends SolarGeneratorBuild {
      /** ticks since the panel was built; loaded panels start unfolded */
      public float unfoldTimer = 1000.0F;
      float partTimer;

      @Override
      public void placed() {
         super.placed();
         this.unfoldTimer = 0.0F;
         if (LargeSolarPanel.this.large) LargeSolarPanel.this.part.ensureParts(this, LargeSolarPanel.this.partsOf(this.rotation));
      }

      @Override
      public void onRemoved() {
         super.onRemoved();
         if (LargeSolarPanel.this.large) MultiPart.removeParts(this, LargeSolarPanel.this.partsOf(this.rotation));
      }

      @Override
      public boolean canPickup() {
         return !LargeSolarPanel.this.large && super.canPickup();
      }

      @Override
      public void updateTile() {
         super.updateTile();
         if (this.unfoldTimer < 1000.0F) this.unfoldTimer += Time.delta;
         if (!LargeSolarPanel.this.large) return;
         this.partTimer += Time.delta;
         if (this.partTimer >= 30.0F) {
            this.partTimer = 0.0F;
            LargeSolarPanel.this.part.ensureParts(this, LargeSolarPanel.this.partsOf(this.rotation));
         }
      }

      @Override
      public void draw() {
         LargeSolarPanel b = LargeSolarPanel.this;
         int r = this.rotation;
         boolean up = b.upright(r);
         float cx = b.centerX(this.x, r), cy = b.centerY(this.y, r);
         // the legs always lie under other blocks (and under conveyors); they slide out from under the body one after
         // another, with a small overshoot at the end
         Draw.z(Layer.blockUnder);
         for (int i = 0; i < 4; i++) {
            TextureRegion lr = b.legRegions[i];
            if (lr == null || !lr.found()) continue;
            float f = Mathf.clamp((this.unfoldTimer - i * LEG_DELAY) / UNFOLD_TIME);
            float p = FOLDED + (1.0F - FOLDED) * Interp.swingOut.apply(f);
            float lx = (up ? b.legY[i] : b.legX[i]) / 4.0F * p, ly = (up ? b.legX[i] : b.legY[i]) / 4.0F * p;
            b.drawLayer(lr, cx + lx, cy + ly, r);
         }
         Draw.z(Layer.block);
         b.drawLayer(b.bodyRegion, cx, cy, r);
         Draw.reset();
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.unfoldTimer = 1000.0F;
      }
   }
}

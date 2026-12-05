package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Tile;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;

/**
 * Cryogenic mold, a 3x1 block: 12 liquid gold + 18 cryofluid/second + 60 power/second -> 3 gold nuggets every 5 seconds.
 * The liquid gold shows between the bottom (sprite layer 3) and the body (layer 1) as much as the mold is filled with it;
 * while it works the yellow lines glow with heat and steam rises.
 *
 * Like the cryofluid mixer: the mold itself is the middle tile and the two end tiles are hidden parts (MultiPart). Only two
 * positions: an even rotation lies as drawn (horizontal), an odd one stands upright (the sprite turned and mirrored).
 */
public class CryoMold extends GenericCrafter {
   /** offsets of the two end tiles from the middle one: lying, standing */
   static final int[][][] PARTS = {
      {{-1, 0}, {1, 0}},
      {{0, -1}, {0, 1}}
   };

   public TextureRegion bottomRegion, liquidRegion, bodyRegion, glassRegion, heatRegion;
   public MultiPart part;

   public CryoMold(String name) {
      super(name);
      this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 50, Items.graphite, 20, Items.silicon, 10, AnomalyMod.quartzGlass, 10}));
      this.size = 1;
      this.health = 200;
      this.rotate = true;
      this.rotateDraw = false;
      this.drawArrow = false;
      this.craftTime = 300.0F;
      this.itemCapacity = 15;
      this.liquidCapacity = 30.0F;
      this.consumeLiquid(AnomalyMod.liquidGold, 12.0F / 300.0F);
      this.consumeLiquid(Liquids.cryofluid, 0.3F);
      this.consumePower(1.0F);
      this.outputItem = new ItemStack(AnomalyMod.goldNugget, 3);
      this.updateEffect = AnomalyMod.moldSteam;
      this.updateEffectChance = 0.12F;
      this.buildType = () -> new CryoMoldBuild();
      this.part = new MultiPart(name + "-part").owner(this);
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      this.liquidRegion = Core.atlas.find(this.name + "-liquid");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      this.glassRegion = Core.atlas.find(this.name + "-glass");
      this.heatRegion = Core.atlas.find(this.name + "-heat");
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

   /** draws one sprite layer as drawn (lying), or standing: turned a quarter and mirrored */
   static void drawLayer(TextureRegion r, float x, float y, int rotation) {
      if (!upright(rotation)) {
         Draw.rect(r, x, y);
      } else {
         float w = r.width * Draw.scl * Draw.xscl, h = r.height * Draw.scl * Draw.yscl;
         Draw.rect(r, x, y, -w, h, -90.0F);
      }
   }

   /** the two end tiles must be free too */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      return super.canPlaceOn(tile, team, rotation) && this.part.canPlaceParts(tile, team, partsOf(rotation));
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      drawLayer(this.region, plan.drawx(), plan.drawy(), plan.rotation);
   }

   public class CryoMoldBuild extends GenericCrafterBuild {
      float partTimer;

      @Override
      public void placed() {
         super.placed();
         CryoMold.this.part.ensureParts(this, partsOf(this.rotation));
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
         this.partTimer += Time.delta;
         if (this.partTimer >= 30.0F) {
            this.partTimer = 0.0F;
            CryoMold.this.part.ensureParts(this, partsOf(this.rotation));
         }
      }

      @Override
      public void draw() {
         int r = this.rotation;
         drawLayer(CryoMold.this.bottomRegion, this.x, this.y, r);
         // liquid gold between the bottom and the body: as see-through as the mold is empty of it
         float fill = Mathf.clamp(this.liquids.get(AnomalyMod.liquidGold) / CryoMold.this.liquidCapacity);
         if (fill > 0.001F) {
            Draw.color(AnomalyMod.liquidGold.color, fill);
            drawLayer(CryoMold.this.liquidRegion, this.x, this.y, r);
            Draw.color();
         }
         drawLayer(CryoMold.this.bodyRegion, this.x, this.y, r);
         // the yellow lines glow with heat while it works: fade in with the warmup and pulse slowly
         float w = this.warmup;
         if (w > 0.001F) {
            float glow = w * (0.65F + 0.35F * Mathf.absin(Time.time, 9.0F, 1.0F));
            Draw.color(Color.valueOf("ff9a3c"), glow);
            drawLayer(CryoMold.this.heatRegion, this.x, this.y, r);
            Draw.color();
            Drawf.light(this.x, this.y, 24.0F, Color.orange, 0.35F * glow);
         }
         drawLayer(CryoMold.this.glassRegion, this.x, this.y, r);
         Draw.reset();
      }
   }
}

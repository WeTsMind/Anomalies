package anomalies;

import arc.graphics.Color;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.content.Items;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.world.Edges;
import mindustry.world.Tile;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.draw.DrawDefault;
import mindustry.world.draw.DrawFlame;
import mindustry.world.draw.DrawMulti;
import mindustry.world.draw.DrawRegion;
import mindustry.world.meta.BuildVisibility;

/**
 * Gold crucible (3x3): 5 gold -> 3 liquid gold + 10 stone per second, 150 power units/second.
 * The body does not turn; only the top layer (-dir) turns with the rotation. The side with the yellow triangle
 * (the front) outputs the liquid gold, the two sides with grey triangles output the stone, and gold is taken in
 * only from the back (the bottom of the sprite). A flame like the silicon furnace's burns in the middle while it works.
 */
public class GoldCrucible extends GenericCrafter {
   public GoldCrucible(String name) {
      super(name);
      this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.graphite, 50, Items.titanium, 50, Items.silicon, 40, AnomalyMod.quartzGlass, 20}));
      this.size = 3;
      this.health = 450;
      this.rotate = true;
      this.rotateDraw = false;
      this.drawArrow = false;
      this.craftTime = 60.0F;
      this.itemCapacity = 20;
      this.liquidCapacity = 20.0F;
      this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.gold, 5}));
      this.consumePower(2.5F);
      this.outputItem = new ItemStack(AnomalyMod.stone, 10);
      this.outputLiquids = LiquidStack.with(new Object[]{AnomalyMod.liquidGold, 3.0F / 60.0F});
      this.updateEffect = AnomalyMod.crucibleSmoke;
      this.updateEffectChance = 0.1F;

      // the top layer is drawn with the yellow triangle up (rotation 1), so it is turned by rotation*90 - 90
      DrawRegion dir = new DrawRegion("-dir") {
         // the vanilla plan preview drops `rotation` when buildingRotate is on, so the preview was off by a quarter turn
         @Override
         public void drawPlan(mindustry.world.Block block, mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
            arc.graphics.g2d.Draw.rect(this.region, plan.drawx() + this.x, plan.drawy() + this.y, plan.rotation * 90.0F + this.rotation);
         }
      };
      dir.buildingRotate = true;
      dir.rotation = -90.0F;
      // the same small flame as the silicon furnace's (-top is an empty sprite, so only the flame and its light are drawn)
      DrawFlame flame = new DrawFlame(Color.valueOf("ffef99"));
      flame.flameRadius = 2.0F;
      flame.flameRadiusMag = 0.6F;
      flame.flameRadiusIn = 1.2F;
      flame.flameRadiusInMag = 0.4F;
      this.drawer = new DrawMulti(new DrawDefault(), dir, flame);
      this.buildType = () -> new GoldCrucibleBuild();
   }

   /** while placing: shows what goes in and out of which side */
   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      this.drawPorts(x * 8.0F + this.offset, y * 8.0F + this.offset, rotation);
   }

   /** markers like the electrolyzer's: liquid gold out of the front, stone out of the sides, gold in from the back */
   void drawPorts(float x, float y, int rotation) {
      float edge = this.size * 8.0F / 2.0F;
      drawPort(AnomalyMod.liquidGold.fullIcon, x, y, rotation, edge, true);
      drawPort(AnomalyMod.stone.fullIcon, x, y, rotation + 1, edge, true);
      drawPort(AnomalyMod.stone.fullIcon, x, y, rotation + 3, edge, true);
      drawPort(AnomalyMod.gold.fullIcon, x, y, rotation + 2, edge, false);
      arc.graphics.g2d.Draw.reset();
   }

   /** an arrow at the edge (outward for an output, inward for the input) and the icon of what passes there */
   static void drawPort(arc.graphics.g2d.TextureRegion icon, float x, float y, int dir, float edge, boolean out) {
      float dx = arc.math.geom.Geometry.d4x(dir), dy = arc.math.geom.Geometry.d4y(dir);
      float ax = x + dx * (edge + 3.0F), ay = y + dy * (edge + 3.0F);
      float ang = dir * 90.0F + (out ? 0.0F : 180.0F);
      arc.graphics.g2d.Draw.color(out ? mindustry.graphics.Pal.accent : mindustry.graphics.Pal.heal);
      arc.graphics.g2d.Fill.tri(
         ax + Angles.trnsx(ang, 2.5F), ay + Angles.trnsy(ang, 2.5F),
         ax + Angles.trnsx(ang + 135.0F, 2.5F), ay + Angles.trnsy(ang + 135.0F, 2.5F),
         ax + Angles.trnsx(ang - 135.0F, 2.5F), ay + Angles.trnsy(ang - 135.0F, 2.5F));
      arc.graphics.g2d.Draw.color();
      arc.graphics.g2d.Draw.rect(icon, x + dx * (edge + 9.0F), y + dy * (edge + 9.0F), 7.0F, 7.0F);
   }

   public class GoldCrucibleBuild extends GenericCrafterBuild {
      /** when the built crucible is selected: the same markers */
      @Override
      public void drawSelect() {
         super.drawSelect();
         GoldCrucible.this.drawPorts(this.x, this.y, this.rotation);
      }

      /** side of this block that `other` touches, relative to the rotation: 0 front, 1 left, 2 back, 3 right */
      int side(Building other) {
         Tile e = Edges.getFacingEdge(other, this);
         int abs = Mathf.mod(Math.round(Angles.angle(this.x, this.y, e.worldx(), e.worldy()) / 90.0F), 4);
         return Mathf.mod(abs - this.rotation, 4);
      }

      /** gold comes in only from the back */
      @Override
      public boolean acceptItem(Building source, Item item) {
         return source != null && source != this && this.side(source) == 2 && super.acceptItem(source, item);
      }

      /** stone goes out of the two sides with the grey triangles */
      @Override
      public boolean canDump(Building to, Item item) {
         int s = this.side(to);
         return s == 1 || s == 3;
      }

      /** liquid gold goes out of the front, with the yellow triangle */
      @Override
      public boolean canDumpLiquid(Building to, Liquid liquid) {
         return this.side(to) == 0;
      }
   }
}

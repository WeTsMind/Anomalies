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
      DrawRegion dir = new DrawRegion("-dir");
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

   public class GoldCrucibleBuild extends GenericCrafterBuild {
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

package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.util.Eachable;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.entities.TargetPriority;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.Autotiler;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.BuildVisibility;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * Quartz duct: moves 15 items/second and holds up to 2 items. Items are drawn between the bottom (sprite layer 2) and the
 * glass top (layer 1). Like the conveyor it joins the ducts and blocks that feed it: the top changes to a turn, a
 * T-joint or a cross (name-top-0..4, name-bottom-0..4, picked by the vanilla Autotiler, the way the duct does it).
 */
public class QuartzDuct extends Block implements Autotiler {
   /** fraction of the tile an item moves per tick: a tile in 8 ticks */
   static final float SPEED = 1.0F / 8.0F;
   /** items keep half a tile apart: one item every 4 ticks = 15 items/second */
   static final float GAP = 0.5F;
   static final int CAPACITY = 2;
   /** drawn size of an item, world units (the glass channel is 4 units wide) */
   static final float ITEM_SIZE = 4.0F;

   public TextureRegion[] topRegions = new TextureRegion[5];
   public TextureRegion[] botRegions = new TextureRegion[5];

   public QuartzDuct(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartz, 1}));
      this.health = 45;
      this.size = 1;
      this.rotate = true;
      this.update = true;
      this.solid = false;
      this.underBullets = true;
      this.hasItems = true;
      this.acceptsItems = true;
      this.unloadable = false;
      this.itemCapacity = CAPACITY;
      this.conveyorPlacement = true;
      this.noUpdateDisabled = false;
      this.group = BlockGroup.transportation;
      this.priority = TargetPriority.transport;
      this.envEnabled = mindustry.world.meta.Env.any;
      this.buildType = () -> new QuartzDuctBuild();
   }

   @Override
   public void setStats() {
      super.setStats();
      this.stats.add(Stat.itemsMoved, 60.0F * SPEED / GAP, StatUnit.itemsSecond);
   }

   @Override
   public void load() {
      super.load();
      for (int i = 0; i < 5; i++) {
         this.topRegions[i] = Core.atlas.find(this.name + "-top-" + i);
         this.botRegions[i] = Core.atlas.find(this.name + "-bottom-" + i);
      }
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   /** joins what feeds it: blocks that output items towards it, or item blocks it looks at */
   @Override
   public boolean blends(Tile tile, int rotation, int otherx, int othery, int otherrot, Block otherblock) {
      return (otherblock.outputsItems() || (this.lookingAt(tile, rotation, otherx, othery, otherblock) && otherblock.hasItems))
         && this.lookingAtEither(tile, rotation, otherx, othery, otherrot, otherblock);
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      int[] bits = this.getTiling(plan, list);
      if (bits == null) return;
      drawTiled(this.botRegions[bits[0]], plan.drawx(), plan.drawy(), bits[1], bits[2], plan.rotation);
      drawTiled(this.topRegions[bits[0]], plan.drawx(), plan.drawy(), bits[1], bits[2], plan.rotation);
   }

   static void drawTiled(TextureRegion r, float x, float y, int xscl, int yscl, int rotation) {
      Draw.rect(r, x, y, r.width * Draw.scl * Draw.xscl * xscl, r.height * Draw.scl * Draw.yscl * yscl, rotation * 90.0F);
   }

   public class QuartzDuctBuild extends Building {
      /** the items inside, the first one is the furthest along */
      public Item[] queue = new Item[CAPACITY];
      /** how far each one is through the tile: 0 = at the edge it came in, 0.5 = middle, 1 = at the front edge */
      public float[] progress = new float[CAPACITY];
      /** the side each one came in from (absolute direction 0..3) */
      public int[] from = new int[CAPACITY];
      public int count;
      public int blendbits, xscl = 1, yscl = 1;
      /** the sides (bit 0 = the front, 1..3 = turning clockwise from it) joined to a block that is not a full square */
      public int under;

      @Override
      public void onProximityUpdate() {
         super.onProximityUpdate();
         int[] bits = QuartzDuct.this.buildBlending(this.tile, this.rotation, null, true);
         this.blendbits = bits[0];
         this.xscl = bits[1];
         this.yscl = bits[2];
         this.under = bits[4];
      }

      @Override
      public void updateTile() {
         float step = SPEED * this.edelta();
         for (int i = 0; i < this.count; i++) {
            // the first one runs to the front edge, the others stay half a tile behind the one ahead
            float limit = i == 0 ? 1.0F : this.progress[i - 1] - GAP;
            this.progress[i] = Math.min(this.progress[i] + step, limit);
         }
         if (this.count > 0 && this.progress[0] >= 1.0F) {
            Building next = this.front();
            Item item = this.queue[0];
            if (next != null && next.team == this.team && next.acceptItem(this, item)) {
               next.handleItem(this, item);
               this.items.remove(item, 1);
               for (int i = 1; i < this.count; i++) {
                  this.queue[i - 1] = this.queue[i];
                  this.progress[i - 1] = this.progress[i];
                  this.from[i - 1] = this.from[i];
               }
               this.count--;
               this.queue[this.count] = null;
            }
         }
      }

      @Override
      public boolean acceptItem(Building source, Item item) {
         if (this.count >= CAPACITY) return false;
         if (this.count > 0 && this.progress[this.count - 1] < GAP) return false;
         // not from the block it feeds
         if (source == null) return true;
         int dir = this.relativeToEdge(source.tile);
         return dir != this.rotation;
      }

      @Override
      public void handleItem(Building source, Item item) {
         if (this.count >= CAPACITY) return;
         int dir = source == null ? -1 : this.relativeToEdge(source.tile);
         this.queue[this.count] = item;
         this.progress[this.count] = 0.0F;
         this.from[this.count] = dir < 0 ? Mathf.mod(this.rotation + 2, 4) : dir;
         this.count++;
         this.items.add(item, 1);
         this.noSleep();
      }

      @Override
      public int removeStack(Item item, int amount) {
         // takes the item of that kind closest to the front (e.g. a turret standing on the block the duct feeds)
         if (amount <= 0 || this.count == 0) return 0;
         int at = -1;
         for (int i = 0; i < this.count; i++) {
            if (this.queue[i] == item) { at = i; break; }
         }
         if (at < 0) return 0;
         this.items.remove(item, 1);
         for (int i = at + 1; i < this.count; i++) {
            this.queue[i - 1] = this.queue[i];
            this.progress[i - 1] = this.progress[i];
            this.from[i - 1] = this.from[i];
         }
         this.count--;
         this.queue[this.count] = null;
         return 1;
      }

      @Override
      public void draw() {
         // three sub-layers shared by all ducts: every bottom, then every item, then every glass top.
         // Items sit on the tile edge when they pass from one duct to the next, so without this the
         // neighbour's bottom or top could be drawn over (or under) half of the item.
         if (this.under != 0) {
            Draw.z(Layer.blockUnder);
            this.drawUnder(QuartzDuct.this.botRegions[0]);
            this.drawUnder(QuartzDuct.this.topRegions[0]);
         }
         Draw.z(Layer.block);
         drawTiled(QuartzDuct.this.botRegions[this.blendbits], this.x, this.y, this.xscl, this.yscl, this.rotation);
         Draw.z(Layer.block + 0.01F);
         // the items, between the bottom and the glass top: from the edge they came in to the middle, then to the front
         for (int i = 0; i < this.count; i++) {
            Item item = this.queue[i];
            if (item == null) continue;
            float p = this.progress[i];
            float h = Vars.tilesize / 2.0F;
            float ix, iy;
            if (p < 0.5F) {
               float t = 1.0F - p * 2.0F;
               ix = this.x + Geometry.d4x(this.from[i]) * h * t;
               iy = this.y + Geometry.d4y(this.from[i]) * h * t;
            } else {
               float t = (p - 0.5F) * 2.0F;
               ix = this.x + Geometry.d4x(this.rotation) * h * t;
               iy = this.y + Geometry.d4y(this.rotation) * h * t;
            }
            Draw.rect(item.fullIcon, ix, iy, ITEM_SIZE, ITEM_SIZE);
         }
         Draw.z(Layer.block + 0.02F);
         drawTiled(QuartzDuct.this.topRegions[this.blendbits], this.x, this.y, this.xscl, this.yscl, this.rotation);
         Draw.z(Layer.block);
      }

      /** half a tile of a straight duct under each such block, so nothing is bare in its cut corners (like the vanilla duct) */
      void drawUnder(TextureRegion region) {
         for (int i = 0; i < 4; i++) {
            if ((this.under & (1 << i)) == 0) continue;
            int dir = this.rotation - i;
            // out of the front: the rear half of the next tile; from the other sides: the front half of a duct leading here
            Draw.rect(QuartzDuct.this.sliced(region, i == 0 ? SliceMode.top : SliceMode.bottom),
               this.x + Geometry.d4x(dir) * Vars.tilesize * 0.75F, this.y + Geometry.d4y(dir) * Vars.tilesize * 0.75F,
               (i == 0 ? dir : dir + 2) * 90.0F);
         }
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.b(this.count);
         for (int i = 0; i < this.count; i++) {
            write.s(this.queue[i].id);
            write.f(this.progress[i]);
            write.b(this.from[i]);
         }
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         int n = read.b();
         this.count = 0;
         for (int i = 0; i < n; i++) {
            Item item = Vars.content.item(read.s());
            float p = read.f();
            int f = read.b();
            if (item != null && this.count < CAPACITY) {
               this.queue[this.count] = item;
               this.progress[this.count] = p;
               this.from[this.count] = f;
               this.count++;
            }
         }
      }
   }
}

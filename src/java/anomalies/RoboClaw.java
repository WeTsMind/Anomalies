package anomalies;

import arc.Core;
import arc.func.Cons;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Point2;
import arc.math.geom.Vec2;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectSet;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.UnitTypes;
import mindustry.entities.EntityCollisions;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.payloads.BuildPayload;
import mindustry.world.blocks.payloads.Payload;
import mindustry.world.blocks.payloads.UnitPayload;
import mindustry.world.blocks.storage.CoreBlock;
import mindustry.world.Build;
import mindustry.world.meta.BuildVisibility;

/**
 * Robo claw (claw.ase): a 2x2 arm that carries blocks (1x1 and 2x2), tier-1 units or items from one chosen tile to
 * another, as far as the arm reaches (about 4.3 tiles). Blocks and units can be put down on free ground or onto payload conveyors (anything that takes
 * payloads), items into any block that takes them (conveyors too). It works over and over: whenever there is something at
 * the pick-up tile, it is carried. The claws spread before a grab, close on the thing, and open again to let it go.
 * <p>
 * The arm has two segments bent at the elbow: segment1 turns about the shoulder (circle), segment2 with the claws about
 * the elbow (its lower diamond); the bend is solved so the grip lands on the target. Sprite parts are cut from the 64x256
 * canvas of claw.ase; positions below are those canvas pixels, the shoulder at (32, 126), the elbow at (32, 66).
 */
public class RoboClaw extends Block {
   public static final int MODE_BLOCK = 0, MODE_UNIT = 1, MODE_ITEM = 2;
   /** "no tile chosen" */
   static final int NONE = -30000;
   /** the arm is drawn at its sprites' own pixel size: canvas px to world units */
   static final float W = 1f / 4f;
   /** ticks to open / close the claws */
   static final float CLAW_TIME = 16f;
   /** ticks between looks over a whole area, and a timer value that means "look at once" */
   static final float SCAN_TIME = 12f, SCAN_NOW = 100f;

   /** the arm in canvas px: the column it stands in, then the y of every joint from the shoulder to the last elbow */
   public float pivotX = 32f;
   public float[] joints = {224f, 150f};
   /** the grip point between the claws, and the claw hinges: px to the sides, and canvas y */
   public float gripY = 86f, hingeX = 4f, hingeY = 100f;
   /** how far a claw turns out when open, degrees */
   public float clawSpread = 32f;
   /** the nearest the grip comes to the shoulder, canvas px */
   public float gripMin = 30f;
   /** ticks for the elbows to go half way over to the other side */
   public float bendTime = 18f;
   /** items carried at once, and the largest block carried */
   public int itemCarry = 10, maxBlockSize = 2;

   /** set by arm(): segment lengths, grip distance stretched straight and at rest (canvas px) */
   float[] len;
   float gripMax, gripRest;
   /** how far the grip gets with the arm stretched straight: the claw takes and puts down only within this */
   public float reach;
   public float rotateSpeed = 3.2f, extendSpeed = 1.1f;   public ObjectSet<UnitType> carriableUnits = new ObjectSet<>();

   public TextureRegion baseRegion;
   /** parts, in drawing order: outlines, then fills */
   Part[] parts;

   /** one sprite of the arm: its centre in canvas px, the segment it moves with (0 and 1 the first) and which claw */
   static class Part {
      final String suffix;
      final float cx, cy;
      final int slide, claw;
      TextureRegion region;

      Part(String suffix, float x, float y, float w, float h, int slide, int claw) {
         this.suffix = suffix;
         this.cx = x + w / 2f;
         this.cy = y + h / 2f;
         this.slide = slide;
         this.claw = claw;
      }
   }

   public RoboClaw(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(AnomalyMod.ruby, 20, Items.silicon, 25));
      this.size = 2;
      this.health = 400;
      this.solid = true;
      this.update = true;
      this.rotate = false;
      this.configurable = true;
      this.saveConfig = true;
      this.buildType = ClawBuild::new;
      this.parts = new Part[]{
            new Part("circle-outline", 13, 205, 38, 38, 0, 0),
            new Part("segment1-outline", 17, 135, 30, 97, 1, 0),
            new Part("segment2-outline", 15, 85, 34, 80, 2, 0),
            new Part("claw-left-outline", 11, 70, 21, 35, 2, -1),
            new Part("claw-right-outline", 32, 70, 21, 35, 2, 1),
            new Part("segment1", 20, 138, 24, 91, 1, 0),
            new Part("circle", 16, 208, 32, 32, 0, 0),
            new Part("claw-left", 14, 73, 16, 29, 2, -1),
            new Part("claw-right", 34, 73, 16, 29, 2, 1),
            new Part("segment2", 18, 88, 28, 74, 2, 0),
      };
      this.arm();
      // whole state, see ClawBuild.state(): {pick-up corner, drop corner, (mode, delay), the other pick-up corner, the
      // other drop corner, (flags, high part of the delay)}, tiles relative to this block; the first versions had three
      this.config(Point2[].class, (ClawBuild b, Point2[] p) -> {
         if (p.length < 3) return;
         boolean full = p.length >= 6;
         b.from.set(p[0]);
         b.to.set(p[1]);
         b.from2.set(full ? p[3] : p[0]);
         b.to2.set(full ? p[4] : p[1]);
         int m = p[2].x;
         if (m != b.mode && b.state == ClawBuild.GO_FROM) b.mode = m;
         b.wantMode = m;
         b.delay = Math.max(p[2].y + (full ? p[5].y << 15 : 0), 0);
         b.emptyOnly = full && (p[5].x & 1) != 0;
         b.leaveMakers = !full || (p[5].x & 2) == 0;
         b.srcTile = b.dstTile = null;
         b.scanTimer = SCAN_NOW;
      });
   }

   /** only the tiles turn with a rotated schematic, not the mode, the timer and the flags */
   @Override
   public Object pointConfig(Object config, Cons<Point2> transformer) {
      if (!(config instanceof Point2[])) return super.pointConfig(config, transformer);
      Point2[] old = (Point2[]) config, out = new Point2[old.length];
      for (int i = 0; i < old.length; i++) {
         out[i] = old[i].cpy();
         if (i != 2 && i != 5 && old[i].x != NONE) transformer.get(out[i]);
      }
      return out;
   }
   /** works out the segment lengths and the reach from the joints; call again after changing them */
   void arm() {
      int n = this.joints.length;
      this.len = new float[n];
      this.gripMax = 0f;
      for (int i = 0; i < n; i++) {
         this.len[i] = this.joints[i] - (i + 1 < n ? this.joints[i + 1] : this.gripY);
         this.gripMax += this.len[i];
      }
      this.gripRest = this.gripMax * 0.7f;
      this.reach = this.gripMax * W;
      this.clipSize = this.reach * 2f + 80f;
   }

   @Override
   public void init() {
      super.init();
      this.carriableUnits.addAll(UnitTypes.dagger, UnitTypes.nova, UnitTypes.crawler, UnitTypes.flare, UnitTypes.mono,
            UnitTypes.risso, UnitTypes.retusa, UnitTypes.stell, UnitTypes.merui, UnitTypes.elude);
      // the mod's own tier-1 units; every unit is loaded by now, but one that failed to load is null
      UnitType[] own = {AnomalyMod.hunter, AnomalyModFixed.crocus, AnomalyModFixed.lavanda, AnomalyModFixed.excavator,
            AnomalyModFixed.laserCrusher, Vars.content.unit(AnomalyModGolden.UNIT)};
      for (UnitType u : own) {
         if (u != null) this.carriableUnits.add(u);
      }
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      for (Part p : this.parts) p.region = Core.atlas.find(this.name + "-" + p.suffix);
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      Drawf.dashCircle(x * Vars.tilesize + this.offset, y * Vars.tilesize + this.offset, this.reach, Pal.placing);
   }

   /**
    * Whether payloads can be put into this block: payload conveyors (and routers), payload blocks (loaders, deconstructors...)
    * and anything flagged so. The payload conveyor does not set Block.acceptsPayload, so it is checked by its class.
    */
   static boolean takesPayloads(Building b) {
      return b.block.acceptsPayload || b.block instanceof mindustry.world.blocks.payloads.PayloadConveyor
            || b.block instanceof mindustry.world.blocks.payloads.PayloadBlock;
   }

   /** payload conveyors and every block that makes, holds or moves payloads: constructors, loaders, unit factories... */
   static boolean handlesPayloads(Block b) {
      return b.acceptsPayload || b.outputsPayload || b instanceof mindustry.world.blocks.payloads.PayloadConveyor
            || b instanceof mindustry.world.blocks.payloads.PayloadBlock;
   }

   public class ClawBuild extends Building {
      static final int GO_FROM = 0, GRAB = 1, GO_TO = 2, RELEASE = 3;

      /** where to take from and where to put: opposite corners of an area, the same tile twice when it is one tile */
      public Point2 from = new Point2(NONE, NONE), to = new Point2(NONE, NONE);
      public Point2 from2 = new Point2(NONE, NONE), to2 = new Point2(NONE, NONE);
      /** blocks: leave a block that still has items in it */
      public boolean emptyOnly;
      /** blocks: never take payload conveyors and the blocks that make or move payloads, only what lies on them */
      public boolean leaveMakers = true;
      /** areas: the tile the claw works with now, null = none found; found anew by findSource() and findDest() */
      Tile srcTile, dstTile;
      /** areas: the last tiles chosen (items and units go round the area), and the time since the last look over it */
      int srcIdx = -1, dstIdx = -1;
      float scanTimer = SCAN_NOW;
      public int mode = MODE_BLOCK, wantMode = MODE_BLOCK;
      public int state = GO_FROM;
      /** arm direction (degrees) and grip distance (world units) */
      public float rot = 90f, dist = RoboClaw.this.gripRest * W;
      /** which way the elbow bends: 1 = segment1 to the left of the grip line, -1 = to the right, between = flipping over */
      public float bend = 1f;
      /** set by pose(): each segment's angle and the joint it turns about, and where the claws really are */
      final float[] dirs = new float[RoboClaw.this.joints.length], jx = new float[RoboClaw.this.joints.length],
            jy = new float[RoboClaw.this.joints.length];
      float endX, endY;
      /** how far the load's middle is off the claws: at the edge of the reach a big block is held by its near side at first */
      float offX, offY;
      /** claw spread, 0 closed .. 1 open */
      public float open = 0f;
      public float timer;
      /** seconds the load must lie at the pick-up tile before the claw takes it (0 = at once), and how long it has lain */
      public int delay;
      public float waited;
      public Payload payload;
      public Item item;
      public int itemAmount;
      /** client side: 0 = not choosing, 1 = choosing the pick-up tile, 2 = the drop tile */
      int picking;
      /** client side: an area is chosen by two taps; its first corner, null = not tapped yet */
      boolean pickArea;
      Point2 corner;

      boolean hasFrom() {
         return this.from.x != NONE;
      }

      boolean hasTo() {
         return this.to.x != NONE;
      }

      boolean areaFrom() {
         return this.hasFrom() && !this.from.equals(this.from2);
      }

      boolean areaTo() {
         return this.hasTo() && !this.to.equals(this.to2);
      }

      /** the tile to take from now */
      Tile fromTile() {
         if (!this.hasFrom()) return null;
         return this.areaFrom() ? this.srcTile : this.cell(this.from, this.from2, 0);
      }

      /** the tile to put onto now */
      Tile toTile() {
         if (!this.hasTo()) return null;
         return this.areaTo() ? this.dstTile : this.cell(this.to, this.to2, 0);
      }

      // ---------------------------------------------------------------- areas

      int cells(Point2 a, Point2 b) {
         return (Math.abs(a.x - b.x) + 1) * (Math.abs(a.y - b.y) + 1);
      }

      /** tile number i of the area, row by row from its bottom left corner */
      Tile cell(Point2 a, Point2 b, int i) {
         int w = Math.abs(a.x - b.x) + 1;
         return Vars.world.tile(this.tile.x + Math.min(a.x, b.x) + i % w, this.tile.y + Math.min(a.y, b.y) + i / w);
      }

      boolean inside(int x, int y, Point2 a, Point2 b) {
         int dx = x - this.tile.x, dy = y - this.tile.y;
         return a.x != NONE && dx >= Math.min(a.x, b.x) && dx <= Math.max(a.x, b.x) && dy >= Math.min(a.y, b.y) && dy <= Math.max(a.y, b.y);
      }

      /** whether what stands on this tile has already been brought: the areas may overlap */
      boolean delivered(int x, int y) {
         return this.inside(x, y, this.to, this.to2);
      }

      boolean usable(Tile t) {
         return t != null && t.build != this && this.canReach(t.worldx(), t.worldy());
      }

      /**
       * Looks over the areas for something to take: sets srcTile, and for items dstTile too. Blocks and units: the one
       * nearest to the claws; items: the next container in turn that has something for the drop place.
       */
      boolean findSource() {
         Tile best = null;
         float bestDst = Float.MAX_VALUE;
         int n = this.hasFrom() ? this.cells(this.from, this.from2) : 0;
         Building last = null;
         for (int k = 0; k < n; k++) {
            int i = this.mode == MODE_ITEM ? (this.srcIdx + 1 + k) % n : k;
            Tile t = this.cell(this.from, this.from2, i);
            if (t == null || t.build == this || this.areaFrom() && !this.usable(t)) continue;
            if (this.mode != MODE_UNIT && (t.build == null || t.build == last)) continue;
            // areas that overlap: items are not taken back out of a drop container
            if (this.mode == MODE_ITEM && this.areaFrom() && this.delivered(t.x, t.y)) continue;
            last = t.build;
            this.srcTile = t;
            if (this.mode == MODE_ITEM) {
               if (this.findItemDest(this.itemSource())) {
                  this.srcIdx = i;
                  return true;
               }
            } else if (this.loadHere()) {
               float d = Mathf.dst2(this.gripX(), this.gripY(), t.worldx(), t.worldy());
               if (d < bestDst) {
                  bestDst = d;
                  best = t;
               }
            }
         }
         this.srcTile = best;
         return best != null;
      }

      /** finds a block of the drop area that takes some item of src */
      boolean findItemDest(Building src) {
         if (src == null) return false;
         if (!this.areaTo()) return this.itemToTake(src, this.itemDest()) != null;
         int n = this.cells(this.to, this.to2);
         Building last = null;
         for (int k = 0; k < n; k++) {
            int i = (this.dstIdx + 1 + k) % n;
            Tile t = this.cell(this.to, this.to2, i);
            if (!this.usable(t) || t.build == null || t.build == last) continue;
            last = t.build;
            this.dstTile = t;
            if (this.itemToTake(src, this.itemDest()) != null) {
               this.dstIdx = i;
               return true;
            }
         }
         this.dstTile = null;
         return false;
      }

      /** finds a tile of the drop area for the load in the claws; blocks fill the area row by row, the rest goes round it */
      Tile findDest() {
         int n = this.cells(this.to, this.to2);
         boolean block = this.payload instanceof BuildPayload;
         for (int k = 0; k < n; k++) {
            int i = block ? k : (this.dstIdx + 1 + k) % n;
            Tile t = this.cell(this.to, this.to2, i);
            if (this.fits(t)) {
               this.dstIdx = i;
               return t;
            }
         }
         return null;
      }

      /** whether the load can be put onto this tile of the drop area now */
      boolean fits(Tile t) {
         if (!this.usable(t)) return false;
         Building b = t.build;
         if (this.itemAmount > 0) {
            return this.item != null && b != null && b.team == this.team && this.give(b, this.item, this.itemAmount, false) > 0;
         }
         if (this.payload == null) return false;
         if (b != null && b.team == this.team && takesPayloads(b)) return b.acceptPayload(b, this.payload);
         if (this.payload instanceof BuildPayload) {
            Block block = ((BuildPayload) this.payload).block();
            int s = block.size, o = (s - 1) / 2;
            // the whole block inside the area, if the area is big enough for it; nothing standing there is replaced
            boolean whole = Math.abs(this.to.x - this.to2.x) + 1 >= s && Math.abs(this.to.y - this.to2.y) + 1 >= s;
            for (int dx = 0; dx < s; dx++) {
               for (int dy = 0; dy < s; dy++) {
                  int x = t.x - o + dx, y = t.y - o + dy;
                  Tile other = Vars.world.tile(x, y);
                  if (other == null || other.build != null || whole && !this.delivered(x, y)) return false;
               }
            }
            return Build.validPlace(block, this.team, t.x, t.y, ((BuildPayload) this.payload).build.rotation, false);
         }
         if (this.payload instanceof UnitPayload) {
            Unit u = ((UnitPayload) this.payload).unit;
            if (u.type.flying) return true;
            EntityCollisions.SolidPred solid = u.solidity();
            if (solid != null && solid.solid(t.x, t.y)) return false;
            return Units.count(t.worldx(), t.worldy(), u.physicSize(), Unit::isGrounded) == 0;
         }
         return false;
      }
      boolean holding() {
         return this.payload != null || this.itemAmount > 0;
      }

      // ---------------------------------------------------------------- what is at the pick-up tile

      /**
       * The payload riding on a payload conveyor (or another payload block) at the pick-up tile that the claw may take in
       * the current mode: a small enough block of this team, or a unit it can carry. Null if none.
       */
      Payload carriedToTake() {
         Tile t = this.fromTile();
         if (t == null || t.build == null || t.build == this || t.build.team != this.team || !takesPayloads(t.build)) return null;
         if (this.delivered(t.x, t.y)) return null;
         Payload p = t.build.getPayload();
         if (this.mode == MODE_BLOCK && p instanceof BuildPayload) {
            BuildPayload bp = (BuildPayload) p;
            return bp.block().size <= RoboClaw.this.maxBlockSize && bp.build.team == this.team && !(bp.block() instanceof CoreBlock)
                  && !this.stillFull(bp.build) && !this.leftAlone(bp.block()) ? p : null;
         }
         if (this.mode == MODE_UNIT && p instanceof UnitPayload) {
            Unit un = ((UnitPayload) p).unit;
            return RoboClaw.this.carriableUnits.contains(un.type) && un.team == this.team ? p : null;
         }
         return null;
      }

      Building blockToTake() {
         Tile t = this.fromTile();
         if (t == null || t.build == null) return null;
         Building b = t.build;
         if (b == this || b.team != this.team || b.block.size > RoboClaw.this.maxBlockSize || !b.canPickup() || b.block instanceof CoreBlock) return null;
         if (b.block instanceof RoboClaw || this.stillFull(b) || this.leftAlone(b.block)) return null;
         if (this.delivered(t.x, t.y) || this.delivered(b.tile.x, b.tile.y)) return null;
         return b;
      }

      /** a block the claw may not carry because of the leaveMakers rule */
      boolean leftAlone(Block b) {
         return this.leaveMakers && handlesPayloads(b);
      }

      /** a block that must be emptied before the claw takes it */
      boolean stillFull(Building b) {
         return this.emptyOnly && b.block.hasItems && b.items != null && b.items.total() > 0;
      }

      Unit unitToTake() {
         Tile t = this.fromTile();
         if (t == null) return null;
         return Units.closest(this.team, t.worldx(), t.worldy(), Vars.tilesize * 1.2f,
               u -> RoboClaw.this.carriableUnits.contains(u.type) && !u.isPlayer() && u.type.allowedInPayloads && !u.dead
                     && u.isAdded() && this.unitInPlace(u));
      }

      /** with a pick-up area, only the units inside it; and never one that has already been brought */
      boolean unitInPlace(Unit u) {
         boolean in = this.inside(u.tileX(), u.tileY(), this.from, this.from2);
         if (this.areaFrom()) return in && !this.delivered(u.tileX(), u.tileY());
         return in || !this.delivered(u.tileX(), u.tileY());
      }

      Building itemSource() {
         Tile t = this.fromTile();
         if (t == null || t.build == null) return null;
         Building b = t.build;
         if (b == this || b.team != this.team || b.items == null || b.items.total() <= 0) return null;
         return b;
      }

      Building itemDest() {
         Tile t = this.toTile();
         if (t == null || t.build == null || t.build == this || t.build.team != this.team) return null;
         return t.build;
      }

      /**
       * Puts up to `amount` items into `dest` (with doIt false only counts how many it would take now); returns how many.
       * Conveyors take a stack at once (their own stack handling puts the items on the belt). Every other block gets
       * them one by one through its own acceptItem / handleItem: the plain stack handling only adds to the block's item
       * count, so blocks that move items themselves (ducts, routers, sorters, bridges...) would hold them stuck.
       */
      int give(Building dest, Item item, int amount, boolean doIt) {
         if (dest.block instanceof mindustry.world.blocks.distribution.Conveyor) {
            int n = dest.acceptStack(item, amount, this);
            if (doIt && n > 0) dest.handleStack(item, n, this);
            return n;
         }
         if (!doIt) return dest.acceptItem(this, item) ? 1 : 0;
         int n = 0;
         while (n < amount && dest.acceptItem(this, item)) {
            dest.handleItem(this, item);
            n++;
         }
         return n;
      }

      /** an item of the source that the drop block takes now, or null */
      Item itemToTake(Building src, Building dest) {
         if (src == null || dest == null || src == dest) return null;
         for (int i = 0; i < Vars.content.items().size; i++) {
            Item it = Vars.content.item(i);
            if (src.items.get(it) > 0 && this.give(dest, it, RoboClaw.this.itemCarry, false) > 0) return it;
         }
         return null;
      }

      // ---------------------------------------------------------------- where the arm goes

      /** the point the grip goes to: over the thing at the pick-up tile, or over the drop place */
      boolean aimPoint(Vec2 out) {
         if (this.state == GO_FROM || this.state == GRAB) {
            Tile t = this.fromTile();
            if (t == null) return false;
            if (t.build != null && t.build != this && (this.mode != MODE_UNIT || takesPayloads(t.build))) return out.set(t.build.x, t.build.y) != null;
            return out.set(t.worldx(), t.worldy()) != null;
         }
         Tile t = this.toTile();
         if (t == null) return false;
         if (t.build != null && t.build != this && (this.itemAmount > 0 || takesPayloads(t.build))) {
            return out.set(t.build.x, t.build.y) != null;
         }
         if (this.payload instanceof BuildPayload) {
            Block b = ((BuildPayload) this.payload).block();
            return out.set(t.worldx() + b.offset, t.worldy() + b.offset) != null;
         }
         return out.set(t.worldx(), t.worldy()) != null;
      }

      /** moves the arm toward the point; true once it is there */
      boolean moveArm(float tx, float ty) {
         float wantRot = Angles.angle(this.x, this.y, tx, ty);
         float wantDist = Mathf.clamp(Mathf.dst(this.x, this.y, tx, ty), RoboClaw.this.gripMin * W, RoboClaw.this.gripMax * W);
         // on a long swing the arm folds in at the elbow and stretches out again near the end
         if (!Angles.within(this.rot, wantRot, 25f)) wantDist = Math.min(wantDist, RoboClaw.this.gripRest * W);
         float before = this.rot;
         this.rot = Angles.moveToward(this.rot, wantRot, RoboClaw.this.rotateSpeed * Time.delta);
         this.dist = Mathf.approachDelta(this.dist, wantDist, RoboClaw.this.extendSpeed);
         // the elbow trails the swing: it bends to the side the arm is coming from, and flips over when the arm turns the
         // other way; at rest it settles fully to the side it is on
         float turned = Angles.angleDist(before, this.rot) * (Angles.angleDist(before + 1f, this.rot) < Angles.angleDist(before, this.rot) ? 1f : -1f);
         float wantBend = Math.abs(turned) > 0.05f ? (turned > 0f ? -1f : 1f) : (this.bend >= 0f ? 1f : -1f);
         this.bend = Mathf.approachDelta(this.bend, wantBend, 1f / RoboClaw.this.bendTime);
         return Angles.within(this.rot, wantRot, 0.5f) && Mathf.equal(this.dist, wantDist, 0.1f) && Math.abs(this.bend) >= 0.999f;
      }

      /** Works out the pose of the arm into dirs, jx / jy and endX / endY, so that the claws are at the grip point. */
      void pose() {
         if (this.dirs.length == 2) this.poseTwo();
         else this.poseThree();
         float px = this.x, py = this.y;
         for (int i = 0; i < this.dirs.length; i++) {
            this.jx[i] = px;
            this.jy[i] = py;
            px += Angles.trnsx(this.dirs[i], RoboClaw.this.len[i] * W);
            py += Angles.trnsy(this.dirs[i], RoboClaw.this.len[i] * W);
         }
         this.endX = px;
         this.endY = py;
      }

      /**
       * One elbow: segment1 points at rot + bend * the elbow angle; segment2 at the grip point. While the bend flips over
       * (|bend| < 1) the claws are a little off the grip point.
       */
      void poseTwo() {
         float l1 = RoboClaw.this.len[0], l2 = RoboClaw.this.len[1];
         float d = Mathf.clamp(this.dist / W, Math.abs(l1 - l2) + 1f, l1 + l2);
         float cosA = Mathf.clamp((l1 * l1 + d * d - l2 * l2) / (2f * l1 * d), -1f, 1f);
         this.dirs[0] = this.rot + (float) Math.toDegrees(Math.acos(cosA)) * this.bend;
         float ex = this.x + Angles.trnsx(this.dirs[0], l1 * W), ey = this.y + Angles.trnsy(this.dirs[0], l1 * W);
         this.dirs[1] = Angles.angle(ex, ey, this.x + Angles.trnsx(this.rot, d * W), this.y + Angles.trnsy(this.rot, d * W));
      }

      /**
       * Two elbows, both at work: they turn by the same angle, found so that the grip is at the right distance. At rest both
       * bend to one side; to flip over, the first elbow goes across and then the second, the angle being found anew all the
       * way, so the claws stay on the grip point (except very near the base, where the half-flipped arm cannot fold enough).
       */
      void poseThree() {
         float d = Math.min(this.dist / W, RoboClaw.this.gripMax);
         float s1 = Mathf.clamp(1f + 2f * this.bend, -1f, 1f), s2 = Mathf.clamp(2f * this.bend - 1f, -1f, 1f);
         // the first angle that brings the grip in to d; the nearest one if none does
         float lo = 0f, hi = -1f, best = 0f, bestLen = Float.MAX_VALUE;
         for (float a = 0f; a <= 170f; a += 5f) {
            float l = this.span(a, s1, s2);
            if (l < bestLen) {
               bestLen = l;
               best = a;
            }
            if (l <= d) {
               hi = a;
               break;
            }
            lo = a;
         }
         if (hi > 0f) {
            for (int i = 0; i < 12; i++) {
               float mid = (lo + hi) / 2f;
               if (this.span(mid, s1, s2) > d) lo = mid;
               else hi = mid;
            }
            best = hi;
         }
         this.span(best, s1, s2);
         this.dirs[0] = this.rot - Mathf.angle(Tmp.v5.x, Tmp.v5.y);
         this.dirs[1] = this.dirs[0] - best * s1;
         this.dirs[2] = this.dirs[1] - best * s2;
      }

      /** distance from the shoulder to the grip (canvas px) with the elbows turned by a * s1 and a * s2; Tmp.v5 = the grip */
      float span(float a, float s1, float s2) {
         float[] l = RoboClaw.this.len;
         double t1 = Math.toRadians(-a * s1), t2 = Math.toRadians(-a * (s1 + s2));
         Tmp.v5.set((float) (l[0] + l[1] * Math.cos(t1) + l[2] * Math.cos(t2)), (float) (l[1] * Math.sin(t1) + l[2] * Math.sin(t2)));
         return Tmp.v5.len();
      }
      /** whether the grip gets to this point without the arm coming apart */
      boolean canReach(float px, float py) {
         float d = Mathf.dst(this.x, this.y, px, py);
         return d >= RoboClaw.this.gripMin * W && d <= RoboClaw.this.reach + 0.01f;
      }

      /**
       * Whether the claw works with the chosen tile t, the load's middle being at the point. The tile being in reach is
       * enough: a block's middle may lie further out than the tile, then the arm stretches as far as it goes and takes the
       * block by its near side (or sets it down from there).
       */
      boolean worksAt(Tile t, float px, float py) {
         return t != null && (this.canReach(t.worldx(), t.worldy()) || this.canReach(px, py));
      }

      /** slides the load toward this offset from the claws; true once it is there */
      boolean shiftLoad(float ox, float oy) {
         Tmp.v3.set(this.offX, this.offY).approachDelta(Tmp.v2.set(ox, oy), 1.2f);
         this.offX = Tmp.v3.x;
         this.offY = Tmp.v3.y;
         return Mathf.within(this.offX, this.offY, ox, oy, 0.2f);
      }

      float gripX() {
         return this.x + Angles.trnsx(this.rot, this.dist);
      }

      float gripY() {
         return this.y + Angles.trnsy(this.rot, this.dist);
      }

      // ---------------------------------------------------------------- work

      @Override
      public void updateTile() {
         Vec2 aim = Tmp.v4;
         this.scanTimer += Time.delta;
         switch (this.state) {
            case GO_FROM: {
               this.open = Mathf.approachDelta(this.open, 1f, 1f / CLAW_TIME);
               if (this.wantMode != this.mode) this.mode = this.wantMode;
               Tile before = this.srcTile;
               boolean load = this.hasLoad();
               // another block of the area: its own time starts (units walk from tile to tile, theirs goes on)
               if (this.areaFrom() && this.srcTile != before && this.mode != MODE_UNIT) this.waited = 0f;
               if (!this.aimPoint(aim)) {
                  this.waited = 0f;
                  this.moveArm(this.x + Angles.trnsx(this.rot, RoboClaw.this.gripRest * W), this.y + Angles.trnsy(this.rot, RoboClaw.this.gripRest * W));
                  break;
               }
               boolean there = this.moveArm(aim.x, aim.y);
               // the timer runs from when there is something to take at the pick-up tile, and starts over if it goes
               if (load) this.waited += Time.delta;
               else this.waited = 0f;
               if (load && there && this.open >= 1f && this.waited >= this.delay * 60f && this.worksAt(this.fromTile(), aim.x, aim.y) && this.tryGrab(aim.x, aim.y)) {
                  this.state = GRAB;
                  this.timer = 0f;
                  this.waited = 0f;
               }
               break;
            }
            case GRAB: {
               this.open = Mathf.approachDelta(this.open, 0f, 1f / CLAW_TIME);
               if (this.open <= 0f) {
                  this.state = GO_TO;
                  this.scanTimer = SCAN_NOW;
                  if (this.payload != null) this.dstTile = null;
               }
               break;
            }
            case GO_TO: {
               this.open = 0f;
               if (!this.holding()) {
                  this.state = RELEASE;
                  break;
               }
               if (this.areaTo() && this.scanTimer >= SCAN_TIME) {
                  // the place may be taken by now; with nowhere to go the claw waits over the last one
                  this.scanTimer = 0f;
                  if (this.dstTile == null || !this.fits(this.dstTile)) {
                     Tile found = this.findDest();
                     if (found != null) this.dstTile = found;
                  }
               }
               if (!this.aimPoint(aim)) {
                  this.shiftLoad(0f, 0f);
                  break;
               }
               float ax = aim.x, ay = aim.y;
               boolean arrived = this.moveArm(ax, ay) && this.worksAt(this.toTile(), ax, ay);
               if (arrived && this.payload != null) {
                  this.pose();
                  arrived = this.shiftLoad(ax - this.endX, ay - this.endY);
               } else {
                  this.shiftLoad(0f, 0f);
               }
               if (arrived) {
                  this.timer += Time.delta;
                  if (this.timer >= 6f) {
                     this.timer = 0f;
                     if ((!this.areaTo() || this.fits(this.dstTile)) && this.tryDrop()) {
                        this.state = RELEASE;
                     }
                  }
               }
               break;
            }
            case RELEASE: {
               this.open = Mathf.approachDelta(this.open, 1f, 1f / CLAW_TIME);
               if (this.open >= 1f) {
                  this.state = GO_FROM;
                  this.scanTimer = SCAN_NOW;
               }
               break;
            }
         }
         if (this.payload != null) {
            this.pose();
            this.payload.set(this.endX + this.offX, this.endY + this.offY, this.payloadRotation());
         }
      }

      float payloadRotation() {
         if (this.payload instanceof UnitPayload) return this.rot;
         if (this.payload instanceof BuildPayload) return ((BuildPayload) this.payload).build.rotation * 90f;
         return 0f;
      }

      /** whether there is something to take in the current mode; with areas, looks for it when the last find is gone */
      boolean hasLoad() {
         boolean area = this.areaFrom() || this.mode == MODE_ITEM && this.areaTo();
         if (this.loadHere()) {
            // when it goes, look again at once
            this.scanTimer = SCAN_NOW;
            return true;
         }
         if (!area || this.scanTimer < SCAN_TIME) return false;
         this.scanTimer = 0f;
         return this.findSource();
      }

      /** whether there is something at the current pick-up tile that the claw would take in the current mode */
      boolean loadHere() {
         if (this.mode == MODE_ITEM) return this.itemToTake(this.itemSource(), this.itemDest()) != null;
         if (this.carriedToTake() != null) return true;
         return this.mode == MODE_UNIT ? this.unitToTake() != null : this.blockToTake() != null;
      }

      /** takes what is under the claws; true if something was taken */
      boolean tryGrab(float px, float py) {
         switch (this.mode) {
            case MODE_BLOCK:
            case MODE_UNIT: {
               // off a payload conveyor first
               if (this.carriedToTake() != null) {
                  Building on = this.fromTile().build;
                  this.payload = on.takePayload();
                  Fx.unitPickup.at(on.x, on.y);
                  break;
               }
               if (this.mode == MODE_UNIT) {
                  Unit u = this.unitToTake();
                  if (u == null) return false;
                  u.remove();
                  if (Vars.net.client()) Vars.netClient.clearRemovedEntity(u.id);
                  this.payload = new UnitPayload(u);
                  Fx.unitPickup.at(u);
                  break;
               }
               Building b = this.blockToTake();
               if (b == null) return false;
               b.pickedUp();
               b.tile.remove();
               b.afterPickedUp();
               this.payload = new BuildPayload(b);
               Fx.unitPickup.at(b);
               break;
            }
            default: {
               Building src = this.itemSource(), dest = this.itemDest();
               Item it = this.itemToTake(src, dest);
               if (it == null) return false;
               int got = src.removeStack(it, RoboClaw.this.itemCarry);
               if (got <= 0) return false;
               this.item = it;
               this.itemAmount = got;
               break;
            }
         }
         this.offX = this.offY = 0f;
         if (this.payload != null) {
            this.pose();
            this.offX = px - this.endX;
            this.offY = py - this.endY;
         }
         Sounds.click.at(this.gripX(), this.gripY(), 0.8f, 0.6f);
         return true;
      }

      /** puts the load down at the drop place; true once nothing is left in the claws */
      boolean tryDrop() {
         Tile t = this.toTile();
         if (t == null) return false;
         if (this.itemAmount > 0) {
            Building dest = this.itemDest();
            if (dest == null || this.item == null) return false;
            this.itemAmount -= this.give(dest, this.item, this.itemAmount, true);
            if (this.itemAmount <= 0) {
               this.item = null;
               this.itemAmount = 0;
               return true;
            }
            return false;
         }
         if (this.payload == null) return true;
         // onto a block that takes payloads (payload conveyors and the like)
         Building at = t.build;
         if (at != null && at != this && at.team == this.team && takesPayloads(at) && at.acceptPayload(at, this.payload)) {
            at.handlePayload(at, this.payload);
            this.payload = null;
            Fx.unitDrop.at(at);
            return true;
         }
         if (this.payload instanceof BuildPayload) {
            BuildPayload bp = (BuildPayload) this.payload;
            int rot = bp.build.rotation;
            if (Build.validPlace(bp.block(), this.team, t.x, t.y, rot, false)) {
               bp.place(t, rot);
               Fx.unitDrop.at(t.worldx() + bp.block().offset, t.worldy() + bp.block().offset);
               this.payload = null;
               return true;
            }
            return false;
         }
         if (this.payload instanceof UnitPayload) {
            UnitPayload up = (UnitPayload) this.payload;
            up.set(t.worldx(), t.worldy(), this.rot);
            // onto a block only if this unit can stand there: dump() checks the unit's own solidity (mechs and tanks
            // over conveyors and other non-solid blocks, legged units over walls, flying units anywhere, naval on water)
            if (up.dump()) {
               Fx.unitDrop.at(t.worldx(), t.worldy());
               this.payload = null;
               return true;
            }
         }
         return false;
      }

      @Override
      public void onDestroyed() {
         // a carried unit is let go, a carried block is lost
         if (this.payload instanceof UnitPayload) {
            ((UnitPayload) this.payload).set(this.gripX(), this.gripY(), this.rot);
            ((UnitPayload) this.payload).dump();
         }
         super.onDestroyed();
      }

      // ---------------------------------------------------------------- drawing

      @Override
      public void draw() {
         RoboClaw b = RoboClaw.this;
         Draw.z(Layer.block);
         Draw.rect(b.baseRegion, this.x, this.y);

         // every segment turns about its own joint, the claws go with the last one; the load hangs where the claws really are
         this.pose();
         float cx = this.endX, cy = this.endY;

         float z = Layer.flyingUnitLow - 1f;
         if (this.payload != null) {
            Draw.z(z - 0.1f);
            this.payload.set(cx + this.offX, cy + this.offY, this.payloadRotation());
            this.payload.draw();
         } else if (this.itemAmount > 0 && this.item != null) {
            Draw.z(z - 0.1f);
            Draw.rect(this.item.fullIcon, cx, cy, 6f, 6f);
         }

         Draw.z(z);
         Draw.reset();
         float spread = this.open * b.clawSpread;
         float px = Draw.scl;
         for (Part p : b.parts) {
            int seg = Math.max(p.slide - 1, 0);
            float ox = this.jx[seg], oy = this.jy[seg];
            float turn = this.dirs[seg] - 90f;
            float lx = p.cx - b.pivotX, ly = b.joints[seg] - p.cy;
            float r = turn;
            if (p.claw != 0) {
               // a claw turns outward about its hinge
               float a = p.claw < 0 ? spread : -spread;
               float hx = p.claw * b.hingeX, hy = b.joints[seg] - b.hingeY;
               Tmp.v1.set(lx - hx, ly - hy).rotate(a).add(hx, hy);
               lx = Tmp.v1.x;
               ly = Tmp.v1.y;
               r += a;
            }
            Tmp.v2.set(lx, ly).scl(px).rotate(turn);
            Draw.rect(p.region, ox + Tmp.v2.x, oy + Tmp.v2.y, p.region.width * px, p.region.height * px, r);
         }
         Draw.z(Layer.block);
      }

      @Override
      public void drawConfigure() {
         super.drawConfigure();
         Drawf.dashCircle(this.x, this.y, RoboClaw.this.reach, this.team.color);
         this.drawAreas();
         if (this.hasFrom() && this.hasTo()) {
            Drawf.dashLine(Pal.placing, this.midX(this.from, this.from2), this.midY(this.from, this.from2), this.midX(this.to, this.to2), this.midY(this.to, this.to2));
         }
         if (this.picking != 0 && this.pickArea && this.corner != null) {
            Tile m = Vars.world.tileWorld(Core.input.mouseWorldX(), Core.input.mouseWorldY());
            if (m != null) this.drawArea(this.corner, this.bounded(m), this.picking == 1 ? Pal.heal : Pal.accent);
         }
      }

      @Override
      public void drawSelect() {
         super.drawSelect();
         this.drawAreas();
      }

      float midX(Point2 a, Point2 b) {
         return (this.tile.x + (a.x + b.x) / 2f) * Vars.tilesize;
      }

      float midY(Point2 a, Point2 b) {
         return (this.tile.y + (a.y + b.y) / 2f) * Vars.tilesize;
      }

      void drawAreas() {
         if (this.hasFrom()) this.drawArea(this.from, this.from2, Pal.heal);
         if (this.hasTo()) this.drawArea(this.to, this.to2, Pal.accent);
      }

      /** one tile: a square; an area: its outline, with the tiles the arm gets to filled */
      void drawArea(Point2 a, Point2 b, Color color) {
         if (a.equals(b)) {
            Drawf.square(this.midX(a, b), this.midY(a, b), Vars.tilesize * 0.6f, 0f, color);
            return;
         }
         Draw.color(color, 0.22f);
         for (int i = 0; i < this.cells(a, b); i++) {
            Tile t = this.cell(a, b, i);
            if (this.usable(t)) Fill.square(t.worldx(), t.worldy(), Vars.tilesize / 2f - 0.5f);
         }
         Draw.color();
         float w = (Math.abs(a.x - b.x) + 1) * Vars.tilesize, h = (Math.abs(a.y - b.y) + 1) * Vars.tilesize;
         Drawf.dashRect(color, this.midX(a, b) - w / 2f, this.midY(a, b) - h / 2f, w, h);
      }
      // ---------------------------------------------------------------- menu

      /** the whole state for configure(); the delay is cut in two, since a point keeps only 16 bits a side when it is sent */
      Point2[] state(Point2 f, Point2 f2, Point2 t, Point2 t2, int m, int d, boolean empty) {
         return new Point2[]{f.cpy(), t.cpy(), new Point2(m, d & 0x7fff), f2.cpy(), t2.cpy(), new Point2((empty ? 1 : 0) | (this.leaveMakers ? 0 : 2), d >> 15)};
      }

      Point2[] stateMode(int m) {
         return this.state(this.from, this.from2, this.to, this.to2, m, this.delay, this.emptyOnly);
      }

      void choose(int what) {
         this.picking = this.picking == what ? 0 : what;
         this.corner = null;
      }
      @Override
      public void buildConfiguration(Table table) {
         this.picking = 0;
         this.corner = null;
         this.pickArea = this.areaFrom() || this.areaTo();
         table.table(Styles.black6, t -> {
            t.margin(6f);
            t.defaults().size(110f, 40f).pad(2f);
            String[] keys = {"anomalies.claw.blocks", "anomalies.claw.units", "anomalies.claw.items"};
            for (int i = 0; i < 3; i++) {
               int m = i;
               t.button(Core.bundle.get(keys[i]), Styles.togglet, () -> this.configure(this.stateMode(m)))
                     .checked(btn -> this.wantMode == m);
            }
            t.row();
            t.button(Core.bundle.get("anomalies.claw.from"), Styles.togglet, () -> this.choose(1))
                  .checked(btn -> this.picking == 1);
            t.button(Core.bundle.get("anomalies.claw.to"), Styles.togglet, () -> this.choose(2))
                  .checked(btn -> this.picking == 2);
            t.button(Core.bundle.get("anomalies.claw.clear"), Styles.cleart,
                  () -> {
                     Point2 none = new Point2(NONE, NONE);
                     this.configure(this.state(none, none, none, none, this.wantMode, this.delay, this.emptyOnly));
                  });
            t.row();
            // off: "from" and "to" are one tile each, on: two taps choose the corners of an area
            t.button(Core.bundle.get("anomalies.claw.area"), Styles.togglet, () -> {
               this.pickArea = !this.pickArea;
               this.corner = null;
            }).checked(btn -> this.pickArea).colspan(3).size(338f, 40f);
            t.row();
            arc.scene.ui.CheckBox empty = t.check(Core.bundle.get("anomalies.claw.empty"), this.emptyOnly,
                  on -> this.configure(this.state(this.from, this.from2, this.to, this.to2, this.wantMode, this.delay, on)))
                  .colspan(3).size(338f, 48f).disabled(c -> this.wantMode != MODE_BLOCK).get();
            empty.getLabel().setWrap(true);
            empty.getLabelCell().growX();
            t.row();
            arc.scene.ui.CheckBox makers = t.check(Core.bundle.get("anomalies.claw.makers"), this.leaveMakers, on -> {
               Point2[] s = this.stateMode(this.wantMode);
               s[5].x = s[5].x & ~2 | (on ? 0 : 2);
               this.configure(s);
            }).colspan(3).size(338f, 48f).disabled(c -> this.wantMode != MODE_BLOCK).get();
            makers.getLabel().setWrap(true);
            makers.getLabelCell().growX();
            t.row();
            // the timer: how long the load lies at the pick-up tile before the claw takes it
            t.add(Core.bundle.get("anomalies.claw.delay")).colspan(2).width(224f).right();
            t.field(String.valueOf(this.delay), arc.scene.ui.TextField.TextFieldFilter.digitsOnly, s -> {
               if (s.isEmpty() || s.length() > 9) return;
               int d = Integer.parseInt(s);
               if (d != this.delay) this.configure(this.state(this.from, this.from2, this.to, this.to2, this.wantMode, d, this.emptyOnly));
            }).width(110f).left();
            t.row();
            t.label(() -> this.picking == 0 ? "" : Core.bundle.get(!this.pickArea ? "anomalies.claw.pick"
                  : this.corner == null ? "anomalies.claw.corner1" : "anomalies.claw.corner2")).colspan(3).size(330f, 24f);
         });
      }

      @Override
      public boolean onConfigureTapped(float wx, float wy) {
         if (this.picking == 0) return false;
         Tile t = Vars.world.tileWorld(wx, wy);
         if (t == null) return true;
         if (t.build == this && this.corner == null) {
            this.picking = 0;
            return true;
         }
         Point2 a, b;
         if (this.pickArea) {
            b = this.bounded(t);
            if (this.corner == null) {
               this.corner = b;
               return true;
            }
            a = this.corner;
            this.corner = null;
         } else {
            a = b = new Point2(t.x - this.tile.x, t.y - this.tile.y);
         }
         // a tile must be in reach, whatever stands on it now: the block may be gone or another one later; of an area at
         // least one tile, the others are left alone
         boolean ok = false;
         for (int i = 0; i < this.cells(a, b) && !ok; i++) ok = this.usable(this.cell(a, b, i));
         if (!ok) {
            Vars.ui.showInfoToast(Core.bundle.get("anomalies.claw.far"), 1.5f);
            return true;
         }
         if (this.picking == 1) this.configure(this.state(a, b, this.to, this.to2, this.wantMode, this.delay, this.emptyOnly));
         else this.configure(this.state(this.from, this.from2, a, b, this.wantMode, this.delay, this.emptyOnly));
         this.picking = 0;
         return true;
      }

      /** the tile relative to this block, no further out than the reach */
      Point2 bounded(Tile t) {
         int max = Mathf.ceil(RoboClaw.this.reach / Vars.tilesize) + 1;
         return new Point2(Mathf.clamp(t.x - this.tile.x, -max, max), Mathf.clamp(t.y - this.tile.y, -max, max));
      }
      @Override
      public boolean onConfigureBuildTapped(Building other) {
         if (this.picking != 0) {
            this.onConfigureTapped(Core.input.mouseWorldX(), Core.input.mouseWorldY());
            return false;
         }
         return super.onConfigureBuildTapped(other);
      }

      @Override
      public void onConfigureClosed() {
         this.picking = 0;
         this.corner = null;
      }

      @Override
      public Object config() {
         return this.stateMode(this.wantMode);
      }

      // ---------------------------------------------------------------- saving

      @Override
      public byte version() {
         return 5;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.i(Point2.pack(this.from.x, this.from.y));
         write.i(Point2.pack(this.to.x, this.to.y));
         write.b(this.mode);
         write.b(this.wantMode);
         write.b(this.state);
         write.f(this.rot);
         write.f(this.dist);
         write.f(this.open);
         write.s(this.item == null ? -1 : this.item.id);
         write.i(this.itemAmount);
         write.bool(this.payload != null);
         if (this.payload != null) Payload.write(this.payload, write);
         write.i(this.delay);
         write.f(this.waited);
         write.i(Point2.pack(this.from2.x, this.from2.y));
         write.i(Point2.pack(this.to2.x, this.to2.y));
         write.bool(this.emptyOnly);
         write.bool(this.leaveMakers);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision < 1) return;
         Point2 f = Point2.unpack(read.i()), t = Point2.unpack(read.i());
         this.from.set(f);
         this.to.set(t);
         this.from2.set(f);
         this.to2.set(t);
         this.mode = read.b();
         this.wantMode = read.b();
         this.state = read.b();
         this.rot = read.f();
         this.dist = read.f();
         this.open = read.f();
         short id = read.s();
         this.item = id < 0 ? null : Vars.content.item(id);
         this.itemAmount = read.i();
         if (this.item == null) this.itemAmount = 0;
         if (read.bool()) this.payload = Payload.read(read);
         if (revision >= 2) {
            this.delay = revision >= 3 ? read.i() : read.s();
            this.waited = read.f();
         }
         if (revision >= 4) {
            this.from2.set(Point2.unpack(read.i()));
            this.to2.set(Point2.unpack(read.i()));
            this.emptyOnly = read.bool();
         }
         if (revision >= 5) this.leaveMakers = read.bool();
      }
   }
}

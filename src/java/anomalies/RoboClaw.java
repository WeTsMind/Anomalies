package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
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
   static final float PIVOT_X = 32f, PIVOT_Y = 224f;
   /** the elbow (segment2 turns about it) and the grip point between the claws, canvas px */
   static final float ELBOW_Y = 150f, GRIP_Y = 86f;
   /** segment lengths (canvas px): shoulder to elbow, elbow to grip */
   static final float LEN1 = PIVOT_Y - ELBOW_Y, LEN2 = ELBOW_Y - GRIP_Y;
   /**
    * The arm is drawn at its sprites' own pixel size; stretched straight it reaches LEN1 + LEN2 = 138 px (about 4.3 tiles): that is the
    * claw's radius, anything further is left alone.
    */
   static final float ARM_SCALE = 1f;
   /** grip distance at rest and the reach limits (canvas px, before ARM_SCALE) */
   static final float GRIP_REST = (LEN1 + LEN2) * 0.7f, GRIP_MIN = 30f, GRIP_MAX = LEN1 + LEN2;
   /** claw hinges, px from the elbow along segment2 */
   static final float HINGE_X = 4f, HINGE_Y = ELBOW_Y - 100f;
   /** canvas px of the scaled arm to world units */
   static final float W = ARM_SCALE / 4f;
   static final float CLAW_SPREAD = 32f;
   /** ticks to open / close the claws */
   static final float CLAW_TIME = 16f;
   /** ticks for the elbow to flip over to the other side */
   static final float BEND_TIME = 18f;
   /** items carried at once */
   static final int ITEM_CARRY = 10;

   /** how far the grip gets with the arm stretched straight: the claw takes and puts down only within this */
   public float reach = GRIP_MAX * W;
   public float rotateSpeed = 3.2f, extendSpeed = 1.1f;
   public ObjectSet<UnitType> carriableUnits = new ObjectSet<>();

   public TextureRegion baseRegion;
   /** parts, in drawing order: outlines, then fills */
   Part[] parts;

   /** one sprite of the arm: its centre in canvas px, what it slides with (0 none, 1 segment1, 2 segment2) and which claw */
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
      this.clipSize = this.reach * 2f + 80f;
      this.buildType = ClawBuild::new;
      this.parts = new Part[]{
            new Part("circle-outline", 13, 205, 38, 38, 0, 0),
            new Part("segment1-outline", 17, 135, 30, 97, 1, 0),
            new Part("segment2-outline", 15, 85, 34, 80, 2, 0),
            new Part("claw-left-outline", 11, 70, 21, 35, 2, -1),
            new Part("claw-right-outline", 32, 70, 21, 35, 2, 1),
            new Part("segment1", 20, 138, 24, 91, 1, 0),
            new Part("claw-left", 14, 73, 16, 29, 2, -1),
            new Part("claw-right", 34, 73, 16, 29, 2, 1),
            new Part("segment2", 18, 88, 28, 74, 2, 0),
            new Part("circle", 16, 208, 32, 32, 0, 0),
      };
      // whole state: {pick-up tile, drop tile, (mode, 0)}, tiles relative to this block
      this.config(Point2[].class, (ClawBuild b, Point2[] p) -> {
         if (p.length < 3) return;
         b.from.set(p[0]);
         b.to.set(p[1]);
         int m = p[2].x;
         if (m != b.mode && b.state == ClawBuild.GO_FROM) b.mode = m;
         b.wantMode = m;
      });
   }

   @Override
   public void init() {
      super.init();
      this.carriableUnits.addAll(UnitTypes.dagger, UnitTypes.nova, UnitTypes.crawler, UnitTypes.flare, UnitTypes.mono,
            UnitTypes.risso, UnitTypes.retusa, UnitTypes.stell, UnitTypes.merui, UnitTypes.elude);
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

   public class ClawBuild extends Building {
      static final int GO_FROM = 0, GRAB = 1, GO_TO = 2, RELEASE = 3;

      public Point2 from = new Point2(NONE, NONE), to = new Point2(NONE, NONE);
      public int mode = MODE_BLOCK, wantMode = MODE_BLOCK;
      public int state = GO_FROM;
      /** arm direction (degrees) and grip distance (world units) */
      public float rot = 90f, dist = GRIP_REST * W;
      /** which way the elbow bends: 1 = segment1 to the left of the grip line, -1 = to the right, between = flipping over */
      public float bend = 1f;
      /** segment1's angle, set by pose() */
      float dir1;
      /** claw spread, 0 closed .. 1 open */
      public float open = 0f;
      public float timer;
      public Payload payload;
      public Item item;
      public int itemAmount;
      /** client side: 0 = not choosing, 1 = choosing the pick-up tile, 2 = the drop tile */
      int picking;

      boolean hasFrom() {
         return this.from.x != NONE;
      }

      boolean hasTo() {
         return this.to.x != NONE;
      }

      Tile fromTile() {
         return this.hasFrom() ? Vars.world.tile(this.tile.x + this.from.x, this.tile.y + this.from.y) : null;
      }

      Tile toTile() {
         return this.hasTo() ? Vars.world.tile(this.tile.x + this.to.x, this.tile.y + this.to.y) : null;
      }

      boolean holding() {
         return this.payload != null || this.itemAmount > 0;
      }

      // ---------------------------------------------------------------- what is at the pick-up tile

      /**
       * The payload riding on a payload conveyor (or another payload block) at the pick-up tile that the claw may take in
       * the current mode: a block up to 2x2 of this team, or a tier-1 unit. Null if none.
       */
      Payload carriedToTake() {
         Tile t = this.fromTile();
         if (t == null || t.build == null || t.build == this || t.build.team != this.team || !takesPayloads(t.build)) return null;
         Payload p = t.build.getPayload();
         if (this.mode == MODE_BLOCK && p instanceof BuildPayload) {
            BuildPayload bp = (BuildPayload) p;
            return bp.block().size <= 2 && bp.build.team == this.team && !(bp.block() instanceof CoreBlock) ? p : null;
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
         if (b == this || b.team != this.team || b.block.size > 2 || !b.canPickup() || b.block instanceof CoreBlock) return null;
         if (b.block instanceof RoboClaw) return null;
         return b;
      }

      Unit unitToTake() {
         Tile t = this.fromTile();
         if (t == null) return null;
         return Units.closest(this.team, t.worldx(), t.worldy(), Vars.tilesize * 1.2f,
               u -> RoboClaw.this.carriableUnits.contains(u.type) && !u.isPlayer() && u.type.allowedInPayloads && !u.dead
                     && u.isAdded());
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
            if (src.items.get(it) > 0 && this.give(dest, it, ITEM_CARRY, false) > 0) return it;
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
         float wantDist = Mathf.clamp(Mathf.dst(this.x, this.y, tx, ty), GRIP_MIN * W, GRIP_MAX * W);
         // on a long swing the arm folds in at the elbow and stretches out again near the end
         if (!Angles.within(this.rot, wantRot, 25f)) wantDist = Math.min(wantDist, GRIP_REST * W);
         float before = this.rot;
         this.rot = Angles.moveToward(this.rot, wantRot, RoboClaw.this.rotateSpeed * Time.delta);
         this.dist = Mathf.approachDelta(this.dist, wantDist, RoboClaw.this.extendSpeed);
         // the elbow trails the swing: it bends to the side the arm is coming from, and flips over when the arm turns the
         // other way; at rest it settles fully to the side it is on
         float turned = Angles.angleDist(before, this.rot) * (Angles.angleDist(before + 1f, this.rot) < Angles.angleDist(before, this.rot) ? 1f : -1f);
         float wantBend = Math.abs(turned) > 0.05f ? (turned > 0f ? -1f : 1f) : (this.bend >= 0f ? 1f : -1f);
         this.bend = Mathf.approachDelta(this.bend, wantBend, 1f / BEND_TIME);
         return Angles.within(this.rot, wantRot, 0.5f) && Mathf.equal(this.dist, wantDist, 0.1f) && Math.abs(this.bend) >= 0.999f;
      }

      /**
       * Pose of the arm into Tmp.v5 (elbow) and Tmp.v6 (where the claws really are), returns segment2's angle. Segment1
       * points at rot + bend * the elbow angle; segment2 at the grip point. While the bend flips over (|bend| < 1) the
       * claws are a little off the grip point.
       */
      float pose() {
         float d = Mathf.clamp(this.dist / W, Math.abs(LEN1 - LEN2) + 1f, LEN1 + LEN2);
         float cosA = Mathf.clamp((LEN1 * LEN1 + d * d - LEN2 * LEN2) / (2f * LEN1 * d), -1f, 1f);
         this.dir1 = this.rot + (float) Math.toDegrees(Math.acos(cosA)) * this.bend;
         float ex = this.x + Angles.trnsx(this.dir1, LEN1 * W), ey = this.y + Angles.trnsy(this.dir1, LEN1 * W);
         float dir2 = Angles.angle(ex, ey, this.x + Angles.trnsx(this.rot, d * W), this.y + Angles.trnsy(this.rot, d * W));
         Tmp.v5.set(ex, ey);
         Tmp.v6.set(ex + Angles.trnsx(dir2, LEN2 * W), ey + Angles.trnsy(dir2, LEN2 * W));
         return dir2;
      }

      /** whether the grip gets to this point without the arm coming apart */
      boolean canReach(float px, float py) {
         float d = Mathf.dst(this.x, this.y, px, py);
         return d >= GRIP_MIN * W && d <= RoboClaw.this.reach + 0.01f;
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
         switch (this.state) {
            case GO_FROM: {
               this.open = Mathf.approachDelta(this.open, 1f, 1f / CLAW_TIME);
               if (this.wantMode != this.mode) this.mode = this.wantMode;
               if (!this.aimPoint(aim)) {
                  this.moveArm(this.x + Angles.trnsx(this.rot, GRIP_REST * W), this.y + Angles.trnsy(this.rot, GRIP_REST * W));
                  break;
               }
               boolean there = this.moveArm(aim.x, aim.y);
               if (there && this.open >= 1f && this.canReach(aim.x, aim.y) && this.tryGrab()) {
                  this.state = GRAB;
                  this.timer = 0f;
               }
               break;
            }
            case GRAB: {
               this.open = Mathf.approachDelta(this.open, 0f, 1f / CLAW_TIME);
               if (this.open <= 0f) this.state = GO_TO;
               break;
            }
            case GO_TO: {
               this.open = 0f;
               if (!this.holding()) {
                  this.state = RELEASE;
                  break;
               }
               if (!this.aimPoint(aim)) break;
               if (this.moveArm(aim.x, aim.y)) {
                  this.timer += Time.delta;
                  if (this.timer >= 6f) {
                     this.timer = 0f;
                     if (this.canReach(aim.x, aim.y) && this.tryDrop()) {
                        this.state = RELEASE;
                     }
                  }
               }
               break;
            }
            case RELEASE: {
               this.open = Mathf.approachDelta(this.open, 1f, 1f / CLAW_TIME);
               if (this.open >= 1f) this.state = GO_FROM;
               break;
            }
         }
         if (this.payload != null) {
            this.pose();
            this.payload.set(Tmp.v6.x, Tmp.v6.y, this.payloadRotation());
         }
      }

      float payloadRotation() {
         if (this.payload instanceof UnitPayload) return this.rot;
         if (this.payload instanceof BuildPayload) return ((BuildPayload) this.payload).build.rotation * 90f;
         return 0f;
      }

      /** takes what is under the claws; true if something was taken */
      boolean tryGrab() {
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
               int got = src.removeStack(it, ITEM_CARRY);
               if (got <= 0) return false;
               this.item = it;
               this.itemAmount = got;
               break;
            }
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

         // two segments bent at the elbow (either way): segment1 turns about the shoulder, segment2 with the claws about
         // the elbow; the load hangs where the claws really are
         float dir2 = this.pose();
         float dir1 = this.dir1;
         float ex = Tmp.v5.x, ey = Tmp.v5.y, cx = Tmp.v6.x, cy = Tmp.v6.y;

         float z = Layer.flyingUnitLow - 1f;
         if (this.payload != null) {
            Draw.z(z - 0.1f);
            this.payload.set(cx, cy, this.payloadRotation());
            this.payload.draw();
         } else if (this.itemAmount > 0 && this.item != null) {
            Draw.z(z - 0.1f);
            Draw.rect(this.item.fullIcon, cx, cy, 6f, 6f);
         }

         Draw.z(z);
         Draw.reset();
         float spread = this.open * CLAW_SPREAD;
         float px = Draw.scl * ARM_SCALE;
         for (Part p : b.parts) {
            boolean upper = p.slide == 2;
            float ox = upper ? ex : this.x, oy = upper ? ey : this.y;
            float turn = (upper ? dir2 : dir1) - 90f;
            float lx = p.cx - PIVOT_X, ly = (upper ? ELBOW_Y : PIVOT_Y) - p.cy;
            float r = turn;
            if (p.claw != 0) {
               // a claw turns outward about its hinge
               float a = p.claw < 0 ? spread : -spread;
               float hx = p.claw * HINGE_X, hy = HINGE_Y;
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
         Tile f = this.fromTile(), t = this.toTile();
         if (f != null) Drawf.square(f.worldx(), f.worldy(), Vars.tilesize * 0.6f, 0f, Pal.heal);
         if (t != null) Drawf.square(t.worldx(), t.worldy(), Vars.tilesize * 0.6f, 0f, Pal.accent);
         if (f != null && t != null) Drawf.dashLine(Pal.placing, f.worldx(), f.worldy(), t.worldx(), t.worldy());
      }

      @Override
      public void drawSelect() {
         super.drawSelect();
         Tile f = this.fromTile(), t = this.toTile();
         if (f != null) Drawf.square(f.worldx(), f.worldy(), Vars.tilesize * 0.6f, 0f, Pal.heal);
         if (t != null) Drawf.square(t.worldx(), t.worldy(), Vars.tilesize * 0.6f, 0f, Pal.accent);
      }

      // ---------------------------------------------------------------- menu

      Point2[] state(Point2 f, Point2 t, int m) {
         return new Point2[]{new Point2(f.x, f.y), new Point2(t.x, t.y), new Point2(m, 0)};
      }

      @Override
      public void buildConfiguration(Table table) {
         this.picking = 0;
         table.table(Styles.black6, t -> {
            t.margin(6f);
            t.defaults().size(110f, 40f).pad(2f);
            String[] keys = {"anomalies.claw.blocks", "anomalies.claw.units", "anomalies.claw.items"};
            for (int i = 0; i < 3; i++) {
               int m = i;
               t.button(Core.bundle.get(keys[i]), Styles.togglet, () -> this.configure(this.state(this.from, this.to, m)))
                     .checked(btn -> this.wantMode == m);
            }
            t.row();
            t.button(Core.bundle.get("anomalies.claw.from"), Styles.togglet, () -> this.picking = this.picking == 1 ? 0 : 1)
                  .checked(btn -> this.picking == 1);
            t.button(Core.bundle.get("anomalies.claw.to"), Styles.togglet, () -> this.picking = this.picking == 2 ? 0 : 2)
                  .checked(btn -> this.picking == 2);
            t.button(Core.bundle.get("anomalies.claw.clear"), Styles.cleart,
                  () -> this.configure(this.state(new Point2(NONE, NONE), new Point2(NONE, NONE), this.wantMode)));
            t.row();
            t.label(() -> this.picking == 0 ? "" : Core.bundle.get("anomalies.claw.pick")).colspan(3).size(330f, 24f);
         });
      }

      @Override
      public boolean onConfigureTapped(float wx, float wy) {
         if (this.picking == 0) return false;
         Tile t = Vars.world.tileWorld(wx, wy);
         if (t == null) return true;
         if (t.build == this) {
            this.picking = 0;
            return true;
         }
         // the grip must get where it will go in work: the middle of the block on the tile when it takes that block (or
         // its items), or puts the load into it (payload conveyors and the like, or items); else the tile itself
         Building on = t.build != null && t.build != this ? t.build : null;
         boolean toBlock = on != null && (this.picking == 1 ? this.wantMode != MODE_UNIT || takesPayloads(on)
               : this.wantMode == MODE_ITEM || takesPayloads(on));
         boolean ok = toBlock ? this.canReach(on.x, on.y) : this.canReach(t.worldx(), t.worldy());
         if (!ok) {
            Vars.ui.showInfoToast(Core.bundle.get("anomalies.claw.far"), 1.5f);
            return true;
         }
         Point2 p = new Point2(t.x - this.tile.x, t.y - this.tile.y);
         if (this.picking == 1) this.configure(this.state(p, this.to, this.wantMode));
         else this.configure(this.state(this.from, p, this.wantMode));
         this.picking = 0;
         return true;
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
      }

      @Override
      public Object config() {
         return this.state(this.from, this.to, this.wantMode);
      }

      // ---------------------------------------------------------------- saving

      @Override
      public byte version() {
         return 1;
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
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision < 1) return;
         Point2 f = Point2.unpack(read.i()), t = Point2.unpack(read.i());
         this.from.set(f);
         this.to.set(t);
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
      }
   }
}

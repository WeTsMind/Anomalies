package anomalies;

import arc.Core;
import arc.Events;
import arc.math.Mathf;
import arc.math.geom.Point2;
import arc.struct.Queue;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.io.SaveFileReader;
import mindustry.io.SaveVersion;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * Turrets that stand on top of other blocks. Vanilla Mindustry keeps one building per tile, so a mounted turret is not
 * a tile building: it is kept here, updated, drawn and saved (as a custom save chunk) by this class.
 * <ul>
 *    <li>Placing: {@link MinigunTurret#canReplace} and {@link MinigunTurret#canPlaceOn} make the game's own placement
 *    check accept the turret over the player's own blocks that fit fully under it (works with any input, also with
 *    mods that replace the input).</li>
 *    <li>Building: the game's builder logic would tear the blocks down, so for the time of the game update the
 *    minigun plans are taken out of the builders' queues. A builder whose nearest job is a minigun builds it here,
 *    step by step like a normal construction site (its build speed, items taken from the core as it grows), with its
 *    usual build beam; its other jobs wait meanwhile, like in vanilla.</li>
 *    <li>Breaking: a deconstruct order on the turret, or on a block under it, takes the turret down first (refunded
 *    like any deconstructed block); the block below stays.</li>
 * </ul>
 */
public final class TurretMounts {
   public static final Seq<MountedTurret> mounts = new Seq<>();
   public static MountPart part;
   public static MinigunTurret minigun;

   /** minigun plans taken out of a builder's queue for the time of the game update */
   static final class Hidden {
      Unit unit;
      Seq<BuildPlan> plans = new Seq<>();
      /** the plan the unit is working on: goes back to the front of the queue */
      BuildPlan active;
      boolean paused;
      float alpha;
   }

   static final Seq<Hidden> hidden = new Seq<>();

   private TurretMounts() {
   }

   public static void init(MinigunTurret turret) {
      minigun = turret;
      part = new MountPart("minigun-turret-part");

      Events.on(EventType.WorldLoadBeginEvent.class, e -> { hidden.clear(); mounts.clear(); });
      Events.on(EventType.ResetEvent.class, e -> { hidden.clear(); mounts.clear(); });
      Events.run(EventType.Trigger.beforeGameUpdate, TurretMounts::beforeUpdate);
      Events.run(EventType.Trigger.afterGameUpdate, TurretMounts::afterUpdate);
      Events.run(EventType.Trigger.draw, TurretMounts::draw);
      Events.run(EventType.Trigger.update, TurretMounts::controlInput);
      Events.run(EventType.Trigger.uiDrawBegin, TurretMounts::hoverBegin);
      Events.run(EventType.Trigger.uiDrawEnd, TurretMounts::hoverEnd);

      SaveVersion.addCustomChunk("anomalies-turret-mounts", new SaveFileReader.CustomChunk() {
         @Override
         public void write(DataOutput out) throws IOException {
            hoverEnd();
            Writes w = new Writes(out);
            // negative first number = format version (old saves start right with the count)
            w.i(-2);
            w.i(mounts.size);
            for (MountedTurret m : mounts) m.write(w);
         }

         @Override
         public void read(DataInput in) throws IOException {
            mounts.clear();
            Reads r = new Reads(in);
            int first = r.i();
            int version = first < 0 ? -first : 1;
            int n = first < 0 ? r.i() : first;
            for (int i = 0; i < n; i++) mounts.add(MountedTurret.read(r, minigun, version));
         }
      });
   }

   // ---------------------------------------------------------------- lookup

   public static MountedTurret at(int pos) {
      for (MountedTurret m : mounts) if (m.pos() == pos) return m;
      return null;
   }

   public static MountedTurret covering(int x, int y) {
      for (MountedTurret m : mounts) if (m.covers(x, y)) return m;
      return null;
   }

   /** the blocks a turret centred on (cx, cy) would stand on */
   public static Seq<Building> hostsAt(int cx, int cy) {
      Seq<Building> out = new Seq<>();
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(cx + dx, cy + dy);
            if (t != null && t.build != null && !(t.build instanceof MountPart.MountPartBuild) && !out.contains(t.build, true)) {
               out.add(t.build);
            }
         }
      }
      return out;
   }

   /** can a turret centred on (cx, cy) go there: bare ground or own blocks that fit fully under it */
   public static boolean validMount(Team team, int cx, int cy) {
      if (Vars.world == null) return false;
      MountedTurret site = at(Point2.pack(cx, cy));
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(cx + dx, cy + dy);
            if (t == null) return false;
            MountedTurret other = covering(t.x, t.y);
            // the own construction site of this very plan is fine
            if (other != null && other != site) return false;
            Building b = t.build;
            if (b == null) {
               if (!Build.validPlaceIgnoreUnits(part, team, t.x, t.y, 0, false, true)) return false;
               continue;
            }
            if (b instanceof MountPart.MountPartBuild) {
               if (site != null && ((MountPart.MountPartBuild)b).link == site.pos()) continue;
               return false;
            }
            if (b.team != team || b instanceof CoreBlock.CoreBuild || b instanceof ConstructBlock.ConstructBuild
                  || b.block.size > 3) {
               return false;
            }
            int minx = b.tile.x + b.block.sizeOffset, miny = b.tile.y + b.block.sizeOffset;
            int maxx = minx + b.block.size - 1, maxy = miny + b.block.size - 1;
            if (minx < cx - 1 || miny < cy - 1 || maxx > cx + 1 || maxy > cy + 1) return false;
         }
      }
      return true;
   }

   /** the turret a deconstruct order at (x, y) goes to first */
   public static MountedTurret forBreak(int x, int y) {
      Tile t = Vars.world.tile(x, y);
      if (t == null) return null;
      if (t.build instanceof MountPart.MountPartBuild) return ((MountPart.MountPartBuild)t.build).mount();
      if (t.build != null) {
         for (MountedTurret m : mounts) if (m.hosts.contains(t.build, true)) return m;
      }
      return covering(x, y);
   }

   public static MountedTurret spawn(MinigunTurret type, Team team, int cx, int cy, float build) {
      MountedTurret m = new MountedTurret(type, team, cx, cy);
      m.build = build;
      mounts.add(m);
      m.refresh();
      return m;
   }

   // ---------------------------------------------------------------- per frame

   // ---------------------------------------------------------------- hover info

   static Tile swapTile;
   static Building swapOld, swapSeat;
   /** the block under the hovered turret (shown in the turret's panel below the turret), null over an empty part */
   public static Building hoverUnder;

   /** the turret under the mouse, finished, or null */
   static MountedTurret hovered() {
      if (Vars.headless || Vars.world == null || !Vars.state.isGame() || mounts.isEmpty()) return null;
      arc.math.geom.Vec2 v = Core.input.mouseWorld();
      Tile t = Vars.world.tileWorld(v.x, v.y);
      if (t == null) return null;
      MountedTurret m = covering(t.x, t.y);
      return m == null || m.removed || m.build < 1.0F ? null : m;
   }

   /**
    * The info panel shows whatever building is on the hovered tile. For the time the UI is updated and drawn the
    * hovered tile of a turret (a block under it or its empty part) shows the turret instead: the normal turret panel.
    */
   static void hoverBegin() {
      hoverEnd();
      MountedTurret m = hovered();
      if (m == null) return;
      arc.math.geom.Vec2 v = Core.input.mouseWorld();
      Tile t = Vars.world.tileWorld(v.x, v.y);
      if (t == null || t.build == null) return;
      hoverUnder = t.build instanceof MountPart.MountPartBuild ? null : t.build;
      m.syncSeat();
      swapTile = t;
      swapOld = t.build;
      swapSeat = m.seat();
      t.build = swapSeat;
   }

   static void hoverEnd() {
      if (swapTile != null && swapTile.build == swapSeat) swapTile.build = swapOld;
      swapTile = null;
      swapOld = null;
      swapSeat = null;
   }

   static void beforeUpdate() {
      hoverEnd();
      restore();
      if (!Vars.state.isGame()) return;
      handlePlans();
      for (int i = mounts.size - 1; i >= 0; i--) {
         if (i < mounts.size) mounts.get(i).update();
      }
   }

   static void afterUpdate() {
      restore();
   }

   static void draw() {
      if (mounts.isEmpty()) return;
      Core.camera.bounds(Tmp.r1);
      for (MountedTurret m : mounts) {
         if (Tmp.r1.overlaps(m.x - 20.0F, m.y - 20.0F, 40.0F, 40.0F)) m.draw();
      }
      // hovering the turret (or a block under it) shows its range, like a turret
      MountedTurret h = Core.scene.hasMouse() ? null : hovered();
      if (h != null) {
         arc.graphics.g2d.Draw.z(mindustry.graphics.Layer.overlayUI);
         mindustry.graphics.Drawf.dashCircle(h.x, h.y, h.type.range, h.team.color);
         arc.graphics.g2d.Draw.reset();
      }
   }

   /** the last tap on a mounted turret (phones): the turret and the time */
   static MountedTurret lastTapMount;
   static float lastTapTime = -1000.0F;

   /**
    * Sitting in a mounted turret, like in a vanilla turret. On a computer: hold the control key (Ctrl by default) and
    * click it. On a phone: tap it twice quickly (as vanilla turrets are taken on phones); tapping twice the turret you
    * sit in gets you out.
    */
   static void controlInput() {
      if (Vars.headless || !Vars.state.isGame() || Vars.player == null || mounts.isEmpty()) return;
      MountedTurret m;
      if (Vars.mobile) {
         if (!Core.input.justTouched()) return;
         float sx = Core.input.mouseX(), sy = Core.input.mouseY();
         if (Core.scene.hasMouse(sx, sy)) return;
         arc.math.geom.Vec2 v = Core.input.mouseWorld(sx, sy);
         m = covering(mindustry.core.World.toTile(v.x), mindustry.core.World.toTile(v.y));
         boolean second = m != null && m == lastTapMount && Time.time - lastTapTime < 30.0F;
         lastTapMount = second ? null : m;
         lastTapTime = second ? -1000.0F : Time.time;
         if (!second) return;
         // a double tap on the turret you are in: get out
         if (m.seat != null && Vars.player.unit() == m.seat.unit()) {
            mindustry.gen.Call.unitClear(Vars.player);
            return;
         }
      } else {
         if (Core.scene.hasMouse() || Core.scene.hasKeyboard()) return;
         if (!Core.input.keyDown(mindustry.input.Binding.control) || !Core.input.keyTap(mindustry.input.Binding.select)) return;
         arc.math.geom.Vec2 v = Core.input.mouseWorld();
         m = covering(mindustry.core.World.toTile(v.x), mindustry.core.World.toTile(v.y));
      }
      if (m == null || m.removed || m.build < 1.0F || m.team != Vars.player.team()) return;
      Unit seat = m.seat().unit();
      if (seat == null || seat.isPlayer()) return;
      seat.set(m.x, m.y);
      seat.rotation(m.rotation);
      if (!seat.isAdded()) seat.add();
      mindustry.gen.Call.unitControl(Vars.player, seat);
   }

   static boolean inRange(Unit u, BuildPlan p) {
      return Vars.state.rules.infiniteResources || u.within(p.drawx(), p.drawy(), u.type.buildRange);
   }

   static void handlePlans() {
      for (Unit u : Groups.unit) {
         if (!u.canBuild()) continue;
         Queue<BuildPlan> q = u.plans();
         if (q.isEmpty()) continue;

         // deconstruct orders on a minigun (or on a block under one): the minigun comes off first
         if (u.updateBuilding()) {
            for (int i = q.size - 1; i >= 0; i--) {
               BuildPlan p = q.get(i);
               if (!p.breaking || !inRange(u, p)) continue;
               MountedTurret m = forBreak(p.x, p.y);
               if (m == null || m.team != u.team) continue;
               q.removeIndex(i);
               m.deconstruct();
            }
         }
         if (q.isEmpty()) continue;

         // the job the builder works on now: the first one in reach (the vanilla rule)
         BuildPlan job = null;
         if (u.updateBuilding()) {
            for (BuildPlan p : q) {
               if (inRange(u, p)) { job = p; break; }
            }
         }

         Hidden h = null;
         for (int i = q.size - 1; i >= 0; i--) {
            BuildPlan p = q.get(i);
            if (p.breaking || !(p.block instanceof MinigunTurret)) continue;
            if (h == null) { h = new Hidden(); h.unit = u; }
            h.plans.insert(0, p);
            q.removeIndex(i);
         }
         if (h == null) continue;
         hidden.add(h);

         if (job == null || job.breaking || !(job.block instanceof MinigunTurret)) continue;
         MinigunTurret type = (MinigunTurret)job.block;
         MountedTurret site = at(Point2.pack(job.x, job.y));
         if (site != null && (site.type != type || site.team != u.team || site.build >= 1.0F)) {
            // something else stands there already
            h.plans.remove(job, true);
            continue;
         }
         if (site == null) {
            if (!validMount(u.team, job.x, job.y)) {
               h.plans.remove(job, true);
               continue;
            }
            site = spawn(type, u.team, job.x, job.y, 0.0F);
            // faces the way it was turned with R while placing
            site.rotation = job.rotation * 90.0F;
         }
         boolean done = site.construct(u);
         job.progress = site.build;
         if (done) {
            h.plans.remove(job, true);
            Fx.placeBlock.at(site.x, site.y, type.size);
            site.refresh();
         } else {
            h.active = job;
         }
         // while it builds the minigun the unit does not work on anything else (like a vanilla builder)
         h.alpha = u.buildAlpha();
         h.paused = true;
         u.updateBuilding(false);
      }
   }

   /** puts the minigun plans back, so the player sees them, the beam is drawn and plans can be cancelled */
   static void restore() {
      for (Hidden h : hidden) {
         Unit u = h.unit;
         if (u == null || !u.isValid()) continue;
         Queue<BuildPlan> q = u.plans();
         for (BuildPlan p : h.plans) {
            if (p == h.active) continue;
            q.addLast(p);
         }
         if (h.active != null) q.addFirst(h.active);
         if (h.paused) {
            u.updateBuilding(true);
            // the paused builder logic let the beam fade; keep it lit
            u.buildAlpha(Mathf.lerpDelta(h.alpha, 1.0F, 0.1F));
         }
      }
      hidden.clear();
   }
}

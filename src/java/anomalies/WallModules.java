package anomalies;

import arc.Events;
import arc.math.Mathf;
import arc.struct.Queue;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.world.Tile;

/**
 * Builds modules onto modular walls, the way {@link TurretMounts} builds miniguns over blocks. The game's builder logic
 * would tear the wall down to put the module there, so for the time of the game update the module plans are taken out
 * of the builders' queues; a builder whose current job is a module builds it here on the wall, step by step, with its
 * usual beam. A deconstruct order on a wall that carries a module takes the module off first; the wall stays.
 */
public final class WallModules {
   static final class Hidden {
      Unit unit;
      Seq<BuildPlan> plans = new Seq<>();
      BuildPlan active;
      boolean paused;
      float alpha;
   }

   static final Seq<Hidden> hidden = new Seq<>();

   private WallModules() {
   }

   public static void init() {
      Events.on(EventType.WorldLoadBeginEvent.class, e -> hidden.clear());
      Events.on(EventType.ResetEvent.class, e -> hidden.clear());
      Events.run(EventType.Trigger.beforeGameUpdate, WallModules::beforeUpdate);
      Events.run(EventType.Trigger.afterGameUpdate, WallModules::restore);
   }

   static void beforeUpdate() {
      restore();
      if (!Vars.state.isGame()) return;
      handlePlans();
   }

   static boolean inRange(Unit u, BuildPlan p) {
      return Vars.state.rules.infiniteResources || u.within(p.drawx(), p.drawy(), u.type.buildRange);
   }

   /** the modular wall with a module (finished or not) on tile (x, y), or null */
   static ModularWall.ModularWallBuild wallWithModule(int x, int y) {
      Tile t = Vars.world.tile(x, y);
      if (t == null || !(t.build instanceof ModularWall.ModularWallBuild)) return null;
      ModularWall.ModularWallBuild w = (ModularWall.ModularWallBuild)t.build;
      return w.module != null ? w : null;
   }

   static void handlePlans() {
      for (Unit u : Groups.unit) {
         if (!u.canBuild()) continue;
         Queue<BuildPlan> q = u.plans();
         if (q.isEmpty()) continue;

         // deconstruct orders on a wall with a module: the module comes off first
         if (u.updateBuilding()) {
            for (int i = q.size - 1; i >= 0; i--) {
               BuildPlan p = q.get(i);
               if (!p.breaking || !inRange(u, p)) continue;
               ModularWall.ModularWallBuild w = wallWithModule(p.x, p.y);
               if (w == null || w.team != u.team) continue;
               q.removeIndex(i);
               w.removeModule();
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
            if (p.breaking || !(p.block instanceof ModuleBlock)) continue;
            if (h == null) { h = new Hidden(); h.unit = u; }
            h.plans.insert(0, p);
            q.removeIndex(i);
         }
         if (h == null) continue;
         hidden.add(h);

         if (job == null || job.breaking || !(job.block instanceof ModuleBlock)) continue;
         ModuleBlock type = (ModuleBlock)job.block;
         ModularWall.ModularWallBuild w = type.wallAt(u.team, job.x, job.y);
         if (w == null || w.module != null && (w.module != type || w.moduleBuild >= 1F)) {
            // no wall there any more, or it already carries a module
            h.plans.remove(job, true);
            continue;
         }
         if (w.module == null) w.startModule(type);
         boolean done = w.constructModule(u);
         job.progress = w.moduleBuild;
         if (done) {
            h.plans.remove(job, true);
            Fx.placeBlock.at(w.x, w.y, type.size);
         } else {
            h.active = job;
         }
         // while it builds the module the unit does not work on anything else (like a vanilla builder)
         h.alpha = u.buildAlpha();
         h.paused = true;
         u.updateBuilding(false);
      }
   }

   /** puts the module plans back, so the player sees them, the beam is drawn and plans can be cancelled */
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
            u.buildAlpha(Mathf.lerpDelta(h.alpha, 1F, 0.1F));
         }
      }
      hidden.clear();
   }
}

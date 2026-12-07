package anomalies;

import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import mindustry.Vars;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.world.Tile;

/**
 * Every unit run by an AI (ground, naval, legged and flying, the mod's own AIs too) plans its way around dangerous
 * anomalies. The ground path costs ({@link AnomalyPaths}) only reach units that use the game's path finder; flying units
 * and AIs that move straight at their target never ask it. So the way ahead is planned here for all of them:
 *
 * A unit looks along its course. When that line runs into the zone of a dangerous anomaly, it takes the shortest way
 * around the circle instead: along the tangent on the side nearer to its course (and back onto its course once past). A
 * unit already inside a zone heads out of it. Ground units never take a tangent that leads into a wall.
 *
 * It runs after the game update: a unit moves by its velocity at the start of its next update, before its AI sets a new
 * one, so the corrected velocity is the way it goes. Host / single player only; players steer themselves.
 */
final class AnomalySteer {
   /** how far ahead (world units) a unit looks, at least, and in ticks of its own speed */
   static final float LOOK_MIN = 96.0F, LOOK_TICKS = 70.0F;
   static final Vec2 tmp = new Vec2();

   static void update() {
      if (!Vars.state.isGame() || Vars.net.client() || !AnomalyPaths.enabled() || AnomalyManager.list.isEmpty()) return;
      for (Unit u : Groups.unit) {
         if (u.dead || u.isPlayer() || u.type instanceof AnomalyHunter) continue;
         float speed = u.vel.len();
         if (speed < 0.05F) continue;
         steer(u, speed);
      }
   }

   static void steer(Unit u, float speed) {
      float heading = u.vel.angle();
      float look = Math.max(LOOK_MIN, speed * LOOK_TICKS);
      float pad = u.hitSize / 2.0F;

      // the nearest zone that blocks the course (or holds the unit)
      Anomaly block = null;
      float blockDst = Float.MAX_VALUE, blockR = 0.0F;
      for (Anomaly a : AnomalyManager.list) {
         if (a == null || a.dead || !DigPaths.dangerousAnomaly(a)) continue;
         // a ball lightning of the unit's own team only strikes enemies
         if (a instanceof TurretBall && ((TurretBall)a).team == u.team) continue;
         float r = (a.tileRadius + AnomalyPaths.MARGIN) * Vars.tilesize + pad;
         float dx = a.x - u.x, dy = a.y - u.y;
         float d = Mathf.len(dx, dy);
         if (d > look + r) continue;
         if (d > r) {
            // ahead of the unit and the course passes through the circle
            float along = dx * Mathf.cosDeg(heading) + dy * Mathf.sinDeg(heading);
            if (along <= 0.0F) continue;
            float side = Math.abs(-dx * Mathf.sinDeg(heading) + dy * Mathf.cosDeg(heading));
            if (side >= r) continue;
         }
         if (d < blockDst) {
            blockDst = d;
            blockR = r;
            block = a;
         }
      }
      if (block == null) return;

      float toCenter = Angles.angle(u.x, u.y, block.x, block.y);
      float target;
      if (blockDst <= blockR) {
         // inside the zone: out the shortest way, a little along the course
         float out = toCenter + 180.0F;
         target = Angles.moveToward(out, heading, 40.0F);
      } else {
         // the two tangents of the circle seen from the unit; the one nearer the course
         float half = (float)Math.toDegrees(Math.asin(Mathf.clamp(blockR / blockDst)));
         float left = toCenter + half, right = toCenter - half;
         boolean leftFirst = Angles.angleDist(left, heading) <= Angles.angleDist(right, heading);
         float first = leftFirst ? left : right, second = leftFirst ? right : left;
         if (!u.type.flying && !u.type.allowLegStep && blocked(u, first)) {
            if (blocked(u, second)) return;
            first = second;
         }
         target = first;
      }
      u.vel.set(tmp.trns(target, speed));
   }

   /** a ground unit going that way would walk into a solid tile within a few tiles */
   static boolean blocked(Unit u, float angle) {
      for (int i = 1; i <= 3; i++) {
         float dist = u.hitSize / 2.0F + i * Vars.tilesize;
         Tile t = Vars.world.tileWorld(u.x + Angles.trnsx(angle, dist), u.y + Angles.trnsy(angle, dist));
         if (t == null || t.solid()) return true;
         // naval units stay on water, ground units that drown keep out of deep water
         if (u.type.naval ? !t.floor().isLiquid : t.floor().isDeep() && u.type.canDrown) return true;
      }
      return false;
   }
}

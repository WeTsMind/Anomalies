package anomalies;

import arc.struct.IntSeq;
import mindustry.Vars;
import mindustry.ai.Pathfinder;
import mindustry.game.Team;
import mindustry.game.Teams;
import mindustry.gen.Building;
import mindustry.gen.Unit;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * Path helpers of the excavator (all on the main thread, sharing static buffers):
 * - {@link #flood}: every tile the unit can walk to without cutting anything (its own buildings and closed terrain are in the way);
 * - {@link #tunnel}: the cheapest way to a tile when walls must be cut out on the way (a wall costs as much as the walk it saves);
 * - {@link #raid}: the cheapest way to an enemy core for an enemy excavator: cutting walls and sawing through buildings, and
 *   keeping out of turret ranges, enemy unit ranges and dangerous anomalies wherever it can.
 * Paths are 4-connected tile lists (array indices, start first): a 1-tile tunnel is wide enough, the unit's tile hitbox is
 * smaller than a tile.
 */
final class DigPaths {
   /** cutting a wall takes 30 s; the unit walks ~4 tiles a second, so a wall is worth ~120 tiles of walking around it */
   static final float WALL_COST = 120.0F;
   /** extra cost of a tile inside a turret range / an enemy unit range / a dangerous anomaly */
   static final float TURRET_DANGER = 600.0F, UNIT_DANGER = 150.0F, ANOMALY_DANGER = 600.0F;
   static final int MAX_EXPAND = 400_000;

   static int[] stamp = new int[0];
   static int gen;
   static float[] g = new float[0];
   static int[] from = new int[0];
   static int[] closed = new int[0];
   static float[] danger = new float[0];
   static int[] heap = new int[0];
   static float[] heapKey = new float[0];
   static int heapSize;
   static final IntSeq queue = new IntSeq();

   static void ensure() {
      int n = Vars.world.width() * Vars.world.height();
      if (stamp.length != n) {
         stamp = new int[n];
         g = new float[n];
         from = new int[n];
         closed = new int[n];
         danger = new float[n];
         gen = 0;
      }
   }

   static Tile tile(int i) {
      return Vars.world.tiles.geti(i);
   }

   /** a tile the unit walks over without cutting anything (the game's own path cost of its unit type) */
   static boolean free(Unit u, Tile t) {
      if (t == null || ExcavatorUnit.terrainWall(t)) return false;
      try {
         Pathfinder.PathCost pc = u.type.pathCost;
         if (pc != null) return pc.getCost(u.team.id, Vars.pathfinder.get(t.x, t.y)) != -1;
      } catch (Throwable ignored) {
      }
      return !t.solid();
   }

   // ---- reachability ----

   /** marks every tile the unit can walk to from where it stands; read with {@link #reached} until the next flood */
   static void flood(Unit u) {
      ensure();
      gen++;
      queue.clear();
      Tile s = u.tileOn();
      if (s == null) return;
      int w = Vars.world.width(), h = Vars.world.height();
      stamp[s.array()] = gen;
      queue.add(s.array());
      for (int qi = 0; qi < queue.size; qi++) {
         int i = queue.get(qi), x = i % w, y = i / w;
         for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), ny = y + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
            int ni = nx + ny * w;
            if (stamp[ni] == gen) continue;
            if (!free(u, tile(ni))) continue;
            stamp[ni] = gen;
            queue.add(ni);
         }
      }
   }

   static boolean reached(Tile t) {
      return t != null && t.array() < stamp.length && stamp[t.array()] == gen;
   }

   // ---- A* ----

   interface Cost {
      /** cost of stepping onto tile i, < 0 = impassable */
      float cost(int i);
   }

   interface Goal {
      boolean is(int i);

      /** a lower bound of the cost left from tile i */
      float h(int i);
   }

   static void push(int node, float key) {
      if (heapSize >= heap.length) {
         heap = java.util.Arrays.copyOf(heap, Math.max(64, heap.length * 2));
         heapKey = java.util.Arrays.copyOf(heapKey, heap.length);
      }
      int i = heapSize++;
      while (i > 0) {
         int p = (i - 1) >> 1;
         if (heapKey[p] <= key) break;
         heap[i] = heap[p];
         heapKey[i] = heapKey[p];
         i = p;
      }
      heap[i] = node;
      heapKey[i] = key;
   }

   static int pop() {
      int top = heap[0];
      int last = heap[--heapSize];
      float lk = heapKey[heapSize];
      int i = 0;
      while (true) {
         int c = 2 * i + 1;
         if (c >= heapSize) break;
         if (c + 1 < heapSize && heapKey[c + 1] < heapKey[c]) c++;
         if (heapKey[c] >= lk) break;
         heap[i] = heap[c];
         heapKey[i] = heapKey[c];
         i = c;
      }
      if (heapSize > 0) {
         heap[i] = last;
         heapKey[i] = lk;
      }
      return top;
   }

   /** cheapest path from tile start to a goal tile (start first, goal last), or null */
   static IntSeq astar(int start, Cost cost, Goal goal) {
      ensure();
      gen++;
      heapSize = 0;
      int w = Vars.world.width(), h = Vars.world.height();
      g[start] = 0.0F;
      from[start] = -1;
      stamp[start] = gen;
      push(start, goal.h(start));
      int expanded = 0;
      while (heapSize > 0) {
         int i = pop();
         if (closed[i] == gen) continue;
         closed[i] = gen;
         if (goal.is(i)) {
            IntSeq path = new IntSeq();
            for (int c = i; c != -1; c = from[c]) path.add(c);
            path.reverse();
            return path;
         }
         if (++expanded > MAX_EXPAND) return null;
         int x = i % w, y = i / w;
         for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), ny = y + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
            int ni = nx + ny * w;
            if (closed[ni] == gen) continue;
            float c = cost.cost(ni);
            if (c < 0.0F) continue;
            float ng = g[i] + c;
            if (stamp[ni] != gen || ng < g[ni]) {
               stamp[ni] = gen;
               g[ni] = ng;
               from[ni] = i;
               push(ni, ng + goal.h(ni));
            }
         }
      }
      return null;
   }

   static float manhattan(int a, int bx, int by) {
      int w = Vars.world.width();
      return Math.abs(a % w - bx) + Math.abs(a / w - by);
   }

   /** the way to the goal tile through the terrain walls in between (free tiles 1, walls {@link #WALL_COST}); null = none */
   static IntSeq tunnel(Unit u, Tile goalTile) {
      Tile s = u.tileOn();
      if (s == null || goalTile == null) return null;
      int gi = goalTile.array(), gx = goalTile.x, gy = goalTile.y;
      return astar(s.array(), i -> {
         Tile t = tile(i);
         if (ExcavatorUnit.terrainWall(t)) return WALL_COST;
         return free(u, t) ? 1.0F : -1.0F;
      }, new Goal() {
         public boolean is(int i) {
            return i == gi;
         }

         public float h(int i) {
            return manhattan(i, gx, gy);
         }
      });
   }

   // ---- enemy raid ----

   static void mark(float wx, float wy, float range, float add) {
      int w = Vars.world.width(), h = Vars.world.height();
      int r = (int)Math.ceil(range / Vars.tilesize);
      int cx = Math.round(wx / Vars.tilesize), cy = Math.round(wy / Vars.tilesize);
      float r2 = range * range;
      for (int x = Math.max(0, cx - r); x <= Math.min(w - 1, cx + r); x++) {
         for (int y = Math.max(0, cy - r); y <= Math.min(h - 1, cy + r); y++) {
            float dx = x * Vars.tilesize - wx, dy = y * Vars.tilesize - wy;
            if (dx * dx + dy * dy <= r2) danger[x + y * w] += add;
         }
      }
   }

   static boolean dangerousAnomaly(Anomaly a) {
      return a instanceof BallLightningAnomaly || a instanceof BlackHoleAnomaly || a instanceof VortexAnomaly || a instanceof FireBurstAnomaly
         || a instanceof ToxicAnomaly || a instanceof WhirlpoolAnomaly || a instanceof WarpAnomaly;
   }

   /** what hurts the unit right now: enemy turret and unit ranges, dangerous anomalies */
   static void buildDanger(Unit u) {
      ensure();
      java.util.Arrays.fill(danger, 0.0F);
      Team team = u.team;
      float pad = u.hitSize / 2.0F + Vars.tilesize;
      for (Teams.TeamData data : Vars.state.teams.present) {
         if (data.team == team || data.team == Team.derelict) continue;
         if (data.buildings != null) {
            for (Building b : data.buildings) {
               if (b.block instanceof Turret && ((Turret)b.block).targetGround) mark(b.x, b.y, ((Turret)b.block).range + pad, TURRET_DANGER);
            }
         }
         if (data.units != null) {
            for (Unit e : data.units) {
               if (e.type.targetGround && e.type.hasWeapons()) mark(e.x, e.y, e.range() + pad, UNIT_DANGER);
            }
         }
      }
      for (Anomaly a : AnomalyManager.list) {
         if (a != null && !a.dead && dangerousAnomaly(a)) mark(a.x, a.y, (a.tileRadius + 2) * Vars.tilesize + pad, ANOMALY_DANGER);
      }
   }

   /** cost of sawing through an enemy building: 10 damage a second against its health, counted as walking time */
   static float sawCost(Building b) {
      return Math.min(3000.0F, 8.0F + b.health * 0.4F);
   }

   /** the cheapest way to the core for an enemy excavator; ends on a tile of the core. null = none */
   static IntSeq raid(Unit u, CoreBlock.CoreBuild core) {
      Tile s = u.tileOn();
      if (s == null || core == null) return null;
      buildDanger(u);
      Team team = u.team;
      Tile ct = core.tile;
      int cx = ct.x, cy = ct.y;
      float half = core.block.size / 2.0F;
      return astar(s.array(), i -> {
         Tile t = tile(i);
         if (t == null) return -1.0F;
         float c;
         Building b = t.build;
         if (b != null && b.team != team) {
            if (b.team == Team.derelict) return -1.0F;
            c = b == core ? 1.0F : sawCost(b);
         } else if (ExcavatorUnit.terrainWall(t)) {
            c = WALL_COST;
         } else if (free(u, t)) {
            c = 1.0F;
         } else {
            return -1.0F;
         }
         return c + danger[i];
      }, new Goal() {
         public boolean is(int i) {
            Tile t = tile(i);
            return t != null && t.build == core;
         }

         public float h(int i) {
            return Math.max(0.0F, manhattan(i, cx, cy) - half);
         }
      });
   }
}

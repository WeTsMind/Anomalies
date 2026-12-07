package anomalies;

import arc.Events;
import arc.struct.IntSet;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Time;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import mindustry.Vars;
import mindustry.ai.ControlPathfinder;
import mindustry.ai.Pathfinder;
import mindustry.game.EventType;
import mindustry.type.UnitType;
import mindustry.world.Tile;

/**
 * Ground units plan their way around dangerous anomalies (the game's own path finding, not steering): the tiles of a
 * dangerous anomaly get a mark in the path finder's tile data (a spare bit, 28), and every path cost of the game is
 * wrapped so a marked tile costs {@link #COST} more. A unit still goes through when there is no other way, or when the
 * way around is far longer. Covers the flow fields (units going to the enemy core) and the RTS command paths.
 * The marks are kept by the host / single player (the path finder does not run on clients).
 */
final class AnomalyPaths {
   static final String KEY = "anom.avoid";
   /** the mark in Pathfinder.tiles; PathTile uses bits 0..27 */
   static final int BIT = 1 << 28;
   /** extra cost of a marked tile: like deep water (70) and a bit more, so a short detour always wins */
   static final int COST = 90;
   /** the marked area reaches this many tiles past the anomaly's radius */
   static final float MARGIN = 1.5F;

   static final IntSet marked = new IntSet(), want = new IntSet();
   static final IdentityHashMap<Pathfinder.PathCost, Pathfinder.PathCost> wrapped = new IdentityHashMap<>();
   static Field tilesField, refreshField;
   static float timer;
   /** read by the path finder thread */
   static volatile boolean on = true;

   public static boolean enabled() {
      try {
         String v = Vars.state.rules.tags.get(KEY);
         return v == null || !v.equals("0");
      } catch (Throwable t) {
         return true;
      }
   }

   public static void set(boolean v) {
      try {
         Vars.state.rules.tags.put(KEY, v ? "1" : "0");
      } catch (Throwable ignored) {
      }
   }

   static void init() {
      try {
         tilesField = Pathfinder.class.getDeclaredField("tiles");
         tilesField.setAccessible(true);
         refreshField = Pathfinder.class.getDeclaredField("needsRefresh");
         refreshField.setAccessible(true);
      } catch (Throwable t) {
         Log.err("[Anomalies] path finder fields not found, units will not plan around anomalies", t);
         return;
      }
      wrapAll();
      Events.on(EventType.ClientLoadEvent.class, e -> wrapAll());
      // a new map has new path data: nothing is marked there yet
      Events.on(EventType.WorldLoadEvent.class, e -> {
         marked.clear();
         timer = 1000.0F;
      });
      Events.run(EventType.Trigger.update, AnomalyPaths::update);
      // the way around for every AI unit, flying ones and direct movers too
      Events.run(EventType.Trigger.afterGameUpdate, AnomalySteer::update);
   }

   /** wraps the costs of the flow fields, of the command paths and the ones the unit types keep themselves */
   static void wrapAll() {
      try {
         wrap(Pathfinder.costTypes);
      } catch (Throwable t) {
         Log.err(t);
      }
      try {
         wrap(ControlPathfinder.costTypes);
      } catch (Throwable t) {
         Log.err(t);
      }
      try {
         for (UnitType u : Vars.content.units()) {
            Pathfinder.PathCost w = u.pathCost == null ? null : wrapped.get(u.pathCost);
            if (w != null) u.pathCost = w;
         }
      } catch (Throwable t) {
         Log.err(t);
      }
   }

   static void wrap(Seq<Pathfinder.PathCost> costs) {
      for (int i = 0; i < costs.size; i++) {
         Pathfinder.PathCost c = costs.get(i);
         if (c == null || c instanceof Wrapped) continue;
         Pathfinder.PathCost w = wrapped.get(c);
         if (w == null) {
            w = new Wrapped(c);
            wrapped.put(c, w);
         }
         costs.set(i, w);
      }
   }

   static final class Wrapped implements Pathfinder.PathCost {
      final Pathfinder.PathCost base;

      Wrapped(Pathfinder.PathCost base) {
         this.base = base;
      }

      @Override
      public int getCost(int team, int tile) {
         int c = this.base.getCost(team, tile & ~BIT);
         if (c < 0 || (tile & BIT) == 0 || !on) return c;
         return c + COST;
      }
   }

   static void update() {
      if (!Vars.state.isGame() || Vars.net.client() || tilesField == null) return;
      if ((timer += Time.delta) < 30.0F) return;
      timer = 0.0F;
      int[] tiles;
      try {
         tiles = (int[])tilesField.get(Vars.pathfinder);
      } catch (Throwable t) {
         return;
      }
      if (tiles == null) return;

      on = enabled();
      want.clear();
      if (on) {
         for (Anomaly a : AnomalyManager.list) {
            if (a != null && !a.dead && DigPaths.dangerousAnomaly(a)) mark(a.x, a.y, (a.tileRadius + MARGIN) * Vars.tilesize, tiles.length);
         }
      }

      boolean changed = false;
      IntSet.IntSetIterator it = marked.iterator();
      while (it.hasNext) {
         int i = it.next();
         if (!want.contains(i) && i < tiles.length && (tiles[i] & BIT) != 0) {
            tiles[i] &= ~BIT;
            changed = true;
            touched(i);
         }
      }
      it = want.iterator();
      while (it.hasNext) {
         int i = it.next();
         // set again also where the game re-packed the tile (a block placed or broken there clears the mark)
         if ((tiles[i] & BIT) == 0) {
            tiles[i] |= BIT;
            changed = true;
            touched(i);
         }
      }
      marked.clear();
      marked.addAll(want);

      // the flow fields are recalculated (the game limits how often)
      if (changed) {
         try {
            refreshField.setBoolean(Vars.pathfinder, true);
         } catch (Throwable ignored) {
         }
      }
   }

   static void mark(float wx, float wy, float range, int n) {
      int w = Vars.world.width(), h = Vars.world.height();
      int r = (int)Math.ceil(range / Vars.tilesize);
      int cx = Math.round(wx / Vars.tilesize), cy = Math.round(wy / Vars.tilesize);
      float r2 = range * range;
      for (int x = Math.max(0, cx - r); x <= Math.min(w - 1, cx + r); x++) {
         for (int y = Math.max(0, cy - r); y <= Math.min(h - 1, cy + r); y++) {
            float dx = x * Vars.tilesize - wx, dy = y * Vars.tilesize - wy;
            int i = x + y * w;
            if (dx * dx + dy * dy <= r2 && i < n) want.add(i);
         }
      }
   }

   /** the command (RTS) paths keep their own cache: tell them the tile changed */
   static void touched(int i) {
      try {
         Tile t = Vars.world.tiles.geti(i);
         if (t != null && Vars.controlPath != null) Vars.controlPath.updateTile(t);
      } catch (Throwable ignored) {
      }
   }
}

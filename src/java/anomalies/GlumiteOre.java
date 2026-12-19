package anomalies;

import arc.Events;
import arc.math.Mathf;
import arc.math.Rand;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.StaticWall;

/**
 * Glumite is a wall ore: when a new map starts (game tick 0, not in the editor, not on a client), veins of it are laid on
 * natural walls, on wall tiles that face open ground (so they can be reached). A vein grows as a blob of 4..12 wall tiles
 * from such a start. Every map gets them once: the rules tag "anom.glumite" marks a map that already has them.
 */
public class GlumiteOre {
   static final String TAG = "anom.glumite";
   /** one vein per this many tiles of map area */
   static final int AREA_PER_VEIN = 1600, MIN = 3, MAX = 40;

   public static void init() {
      Events.on(EventType.WorldLoadEvent.class, e -> {
         try {
            generate();
         } catch (Throwable t) {
            arc.util.Log.err("Anomalies: glumite generation failed", t);
         }
      });
   }

   /** a natural wall tile without ore */
   static boolean wall(Tile t) {
      return t != null && t.block() instanceof StaticWall && t.overlay() == Blocks.air;
   }

   /** a wall tile that touches open ground on one of its 4 sides */
   static boolean exposed(Tile t) {
      for (int d = 0; d < 4; d++) {
         Tile n = t.nearby(d);
         if (n != null && !n.solid() && !n.floor().isDeep() && n.floor() != Blocks.space && n.floor() != Blocks.empty) return true;
      }
      return false;
   }

   static void generate() {
      if (Vars.net.client() || Vars.state.isEditor() || Vars.world.isGenerating() || AnomalyMod.glumiteOre == null) return;
      if (Vars.state.rules.tags.containsKey(TAG)) return;
      Vars.state.rules.tags.put(TAG, "1");
      if (Vars.state.tick > 1.0D) return; // an old save: leave its map alone

      int w = Vars.world.width(), h = Vars.world.height();
      if (w < 20 || h < 20) return;
      Rand rand = new Rand();
      int want = Math.min(MAX, Math.max(MIN, w * h / AREA_PER_VEIN));
      int placed = 0;
      int[] xs = new int[want], ys = new int[want];
      for (int attempt = 0; attempt < want * 200 && placed < want; attempt++) {
         int cx = rand.random(2, w - 3), cy = rand.random(2, h - 3);
         Tile start = Vars.world.tile(cx, cy);
         if (!wall(start) || !exposed(start) || RubyOre.nearCore(cx, cy)) continue;
         boolean close = false;
         for (int i = 0; i < placed; i++) if (Mathf.dst(xs[i], ys[i], cx, cy) < 12.0F) close = true;
         if (close) continue;

         // grow the vein: random walk over neighbouring wall tiles, preferring the ones facing open ground
         int size = rand.random(4, 12);
         Tile cur = start;
         start.setOverlay(AnomalyMod.glumiteOre);
         int n = 1;
         for (int step = 0; step < size * 8 && n < size; step++) {
            Tile next = cur.nearby(rand.random(3));
            if (next == null || !(next.block() instanceof StaticWall)) continue;
            if (Mathf.dst(next.x, next.y, cx, cy) > 3.5F) continue;
            cur = next;
            if (next.overlay() == Blocks.air && (exposed(next) || rand.chance(0.35))) {
               next.setOverlay(AnomalyMod.glumiteOre);
               n++;
            }
         }
         xs[placed] = cx;
         ys[placed] = cy;
         placed++;
      }
   }
}

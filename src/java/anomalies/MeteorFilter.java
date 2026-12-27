package anomalies;

import arc.math.Mathf;
import arc.math.Rand;
import arc.math.geom.Geometry;
import arc.math.geom.Point2;
import arc.util.noise.Simplex;
import mindustry.content.Blocks;
import mindustry.gen.Iconc;
import mindustry.gen.PackedTileData;
import mindustry.maps.filters.FilterOption;
import mindustry.maps.filters.GenerateFilter;
import mindustry.world.Block;

import java.lang.reflect.Constructor;

/**
 * Meteor map generator ("метеоритный генератор"), a filter of the map editor's Generate window (and of the custom game
 * map filters). The whole map becomes open space with meteors floating in it:
 *  - each meteor is a lumpy round rock of ferric stone, regolith, ice, stone or meteorite floor, sometimes with patches of another kind;
 *  - some neighbouring meteors are joined by straight bridges of metal floor (metal floor 1);
 *  - big meteors can have craters: rings, or parts of rings, of cliffs;
 *  - clumps of meteorite wall stand on the meteors, never on the way from bridge to bridge.
 *
 * The editor calls apply(GenerateInput) once per tile, in any order (the preview even skips tiles), so the whole layout
 * is worked out once per seed, map size and settings and then only looked up.
 */
public class MeteorFilter extends GenerateFilter {
   /** how many meteors: 1 = the usual amount for the map size */
   public float amount = 1.0F;
   /** how big the meteors are */
   public float size = 1.0F;
   /** chance that two neighbouring meteors are joined by a bridge */
   public float bridges = 0.6F;
   /** how many craters the meteors have */
   public float craters = 1.0F;
   /** how much meteorite wall stands on the meteors */
   public float walls = 1.0F;

   /** the meteor rocks */
   static Block[] rocks() {
      return new Block[]{Blocks.ferricStone, Blocks.regolith, Blocks.ice, Blocks.stone, AnomalyMod.meteorFloor};
   }

   transient volatile Layout layout;

   @Override
   public FilterOption[] options() {
      return new FilterOption[]{
         slider("meteor-amount", () -> this.amount, f -> this.amount = f, 0.2F, 3.0F, 0.1F),
         slider("meteor-size", () -> this.size, f -> this.size = f, 0.4F, 2.5F, 0.1F),
         slider("meteor-bridges", () -> this.bridges, f -> this.bridges = f, 0.0F, 1.0F, 0.05F),
         slider("meteor-craters", () -> this.craters, f -> this.craters = f, 0.0F, 3.0F, 0.1F),
         slider("meteor-walls", () -> this.walls, f -> this.walls = f, 0.0F, 3.0F, 0.1F)
      };
   }

   /** the slider option's constructor is package-private in the game */
   static FilterOption slider(String name, arc.func.Floatp get, arc.func.Floatc set, float min, float max, float step) {
      try {
         Class<?> c = Class.forName("mindustry.maps.filters.FilterOption$SliderOption");
         Constructor<?> k = c.getDeclaredConstructor(String.class, arc.func.Floatp.class, arc.func.Floatc.class,
            float.class, float.class, float.class);
         k.setAccessible(true);
         return (FilterOption)k.newInstance(name, get, set, min, max, step);
      } catch (Exception e) {
         throw new RuntimeException("meteor filter: no slider option", e);
      }
   }

   @Override
   public char icon() {
      return Iconc.planet;
   }

   @Override
   public void apply(GenerateInput in) {
      Layout l = this.layout(in.width, in.height);
      if (in.x < 0 || in.y < 0 || in.x >= l.w || in.y >= l.h) return;
      int i = in.x + in.y * l.w;
      in.floor = l.floor[i];
      in.overlay = Blocks.air;
      if (l.cliff[i] != 0) {
         in.block = Blocks.cliff;
         in.packedData = PackedTileData.get(0, l.cliff[i], (byte)0, (byte)0);
      } else {
         in.block = l.rock[i] ? AnomalyMod.meteorWall : Blocks.air;
         in.packedData = 0L;
      }
   }

   Layout layout(int w, int h) {
      Layout l = this.layout;
      if (l != null && l.matches(this, w, h)) return l;
      synchronized (this) {
         l = this.layout;
         if (l == null || !l.matches(this, w, h)) {
            l = new Layout(this, w, h);
            this.layout = l;
         }
         return l;
      }
   }

   /** the generated map */
   static class Layout {
      final int w, h, seed;
      final float amount, size, bridges, craters, walls;
      final Block[] floor;
      /** cliff directions (the vanilla cliff's tile data), 0 = no cliff */
      final byte[] cliff;
      /** meteorite wall here */
      final boolean[] rock;
      /** the ways between the bridges, kept free of meteorite wall */
      final boolean[] way;

      boolean matches(MeteorFilter f, int w, int h) {
         return this.w == w && this.h == h && this.seed == f.seed && this.amount == f.amount && this.size == f.size
            && this.bridges == f.bridges && this.craters == f.craters && this.walls == f.walls;
      }

      Layout(MeteorFilter f, int w, int h) {
         this.w = w;
         this.h = h;
         this.seed = f.seed;
         this.amount = f.amount;
         this.size = f.size;
         this.bridges = f.bridges;
         this.craters = f.craters;
         this.walls = f.walls;
         int n = w * h;
         this.floor = new Block[n];
         this.cliff = new byte[n];
         this.rock = new boolean[n];
         this.way = new boolean[n];
         for (int i = 0; i < n; i++) this.floor[i] = Blocks.space;
         // 0 space, 1 meteor, 2 bridge
         byte[] kind = new byte[n];
         boolean[] wall = new boolean[n];
         Rand rand = new Rand(this.seed * 7919L + 13);
         Block[] rocks = rocks();

         // the meteors: centre, size, shape and rock
         int min = Math.min(w, h);
         int count = Mathf.clamp(Math.round(this.amount * w * h / 1800.0F), 1, 80);
         float[] mx = new float[count], my = new float[count], mr = new float[count];
         int made = 0;
         for (int m = 0; m < count; m++) {
            float r = (6.0F + rand.random(4.0F) + rand.random(min * 0.11F)) * this.size;
            r = Math.min(r, min * 0.45F);
            float bx = 0, by = 0;
            boolean ok = false;
            // keep the meteors apart (a little overlap is fine: they fuse like in the example)
            for (int tries = 0; tries < 40 && !ok; tries++) {
               float pad = Math.min(r + 2.0F, min / 2.0F);
               bx = rand.random(pad, w - pad);
               by = rand.random(pad, h - pad);
               ok = true;
               for (int o = 0; o < made; o++) {
                  if (Mathf.dst(bx, by, mx[o], my[o]) < (r + mr[o]) * 0.8F) { ok = false; break; }
               }
            }
            if (!ok) continue;
            mx[made] = bx;
            my[made] = by;
            mr[made] = r;
            made++;
         }

         for (int m = 0; m < made; m++) {
            float cx = mx[m], cy = my[m], r = mr[m];
            Block rock = rocks[rand.random(rocks.length - 1)];
            Block patch = rand.chance(0.55) ? rocks[rand.random(rocks.length - 1)] : null;
            int noiseSeed = rand.nextInt();
            // lumpy outline: a few slow waves around the edge
            float[] amp = new float[4], phase = new float[4];
            for (int k = 0; k < 4; k++) {
               amp[k] = rand.random(0.03F, 0.16F) / (1 + k * 0.6F);
               phase[k] = rand.random(Mathf.PI2);
            }
            int reach = (int)(r * 1.35F) + 3;
            for (int y = (int)cy - reach; y <= (int)cy + reach; y++) {
               for (int x = (int)cx - reach; x <= (int)cx + reach; x++) {
                  if (x < 0 || y < 0 || x >= w || y >= h) continue;
                  float dx = x - cx, dy = y - cy;
                  float ang = Mathf.atan2(dx, dy);
                  float edge = 1.0F;
                  for (int k = 0; k < 4; k++) edge += amp[k] * Mathf.sin(ang * (k + 2) + phase[k]);
                  float rough = (Simplex.noise2d(noiseSeed, 2, 0.5, 1.0 / 6.0, x, y) - 0.5F) * 4.0F;
                  if (Mathf.len(dx, dy) > r * edge + rough) continue;
                  int i = x + y * w;
                  kind[i] = 1;
                  this.floor[i] = patch != null && Simplex.noise2d(noiseSeed + 1, 2, 0.4, 1.0 / 13.0, x, y) > 0.6F ? patch : rock;
               }
            }
         }

         // bridges along the shortest links between the meteors (a minimum spanning tree), so they never cross much
         if (made > 1) {
            boolean[] in = new boolean[made];
            float[] best = new float[made];
            int[] from = new int[made];
            for (int i = 0; i < made; i++) { best[i] = Float.MAX_VALUE; from[i] = -1; }
            best[0] = 0;
            for (int step = 0; step < made; step++) {
               int u = -1;
               for (int i = 0; i < made; i++) if (!in[i] && (u == -1 || best[i] < best[u])) u = i;
               in[u] = true;
               if (from[u] >= 0 && rand.chance(this.bridges)) {
                  this.bridge(kind, mx[from[u]], my[from[u]], mx[u], my[u], 1 + rand.random(1));
               }
               for (int v = 0; v < made; v++) {
                  if (in[v]) continue;
                  float d = Mathf.dst(mx[u], my[u], mx[v], my[v]);
                  if (d < best[v]) { best[v] = d; from[v] = u; }
               }
            }
         }

         // craters: rings (or parts of rings) of cliffs on the bigger meteors
         for (int m = 0; m < made; m++) {
            float r = mr[m];
            if (r < 9.0F) continue;
            int number = (int)(this.craters * r / 14.0F * rand.random(0.4F, 1.4F) + rand.random(0.6F));
            for (int c = 0; c < number; c++) {
               float cr = 2.5F + rand.random(r * 0.35F);
               float d = rand.random(Math.max(0.0F, r * 0.75F - cr));
               float a = rand.random(Mathf.PI2);
               float ccx = mx[m] + Mathf.cos(a) * d, ccy = my[m] + Mathf.sin(a) * d;
               // some craters are worn down: only an arc of the ring is left
               boolean arc = rand.chance(0.4);
               float a0 = rand.random(360.0F), span = rand.random(120.0F, 260.0F);
               int reach = (int)cr + 2;
               for (int y = (int)ccy - reach; y <= (int)ccy + reach; y++) {
                  for (int x = (int)ccx - reach; x <= (int)ccx + reach; x++) {
                     if (x < 0 || y < 0 || x >= w || y >= h) continue;
                     int i = x + y * w;
                     if (kind[i] != 1) continue;
                     float dd = Mathf.dst(x, y, ccx, ccy);
                     if (Math.abs(dd - cr) > 0.95F) continue;
                     if (arc) {
                        float ang = Mathf.angle(x - ccx, y - ccy);
                        if (Mathf.mod(ang - a0, 360.0F) > span) continue;
                     }
                     wall[i] = true;
                  }
               }
            }
         }

         // walls -> cliffs, the way the game's generators do it: a wall tile next to open ground becomes a cliff
         // that faces it, a wall with no open ground around goes away
         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               int i = x + y * w;
               if (!wall[i]) continue;
               int bits = 0;
               for (int k = 0; k < 8; k++) {
                  Point2 p = Geometry.d8[k];
                  int ox = x + p.x, oy = y + p.y;
                  if (ox < 0 || oy < 0 || ox >= w || oy >= h) continue;
                  if (!wall[ox + oy * w]) bits |= 1 << k;
               }
               this.cliff[i] = (byte)bits;
            }
         }

         // clumps of meteorite wall; an own random, so that the meteors and craters of a seed stay as they were
         Rand rocky = new Rand(this.seed * 6271L + 101);
         for (int m = 0; m < made; m++) {
            float r = mr[m];
            int number = Math.round(this.walls * r / 5.0F * rocky.random(0.6F, 1.4F));
            for (int c = 0; c < number; c++) {
               float cr = 1.4F + rocky.random(r * 0.22F);
               float d = r * Mathf.sqrt(rocky.random(0.05F, 1.0F));
               float a = rocky.random(Mathf.PI2);
               float ccx = mx[m] + Mathf.cos(a) * d, ccy = my[m] + Mathf.sin(a) * d;
               int noiseSeed = rocky.nextInt();
               int reach = (int)(cr * 1.6F) + 2;
               for (int y = (int)ccy - reach; y <= (int)ccy + reach; y++) {
                  for (int x = (int)ccx - reach; x <= (int)ccx + reach; x++) {
                     if (x < 0 || y < 0 || x >= w || y >= h) continue;
                     int i = x + y * w;
                     if (kind[i] != 1 || this.way[i] || nearWall(wall, x, y)) continue;
                     float rough = (Simplex.noise2d(noiseSeed, 2, 0.5, 1.0 / 5.0, x, y) - 0.5F) * cr * 1.1F;
                     if (Mathf.dst(x, y, ccx, ccy) <= cr + rough) this.rock[i] = true;
                  }
               }
            }
         }
      }

      /** a crater's cliff on the tile or next to it */
      boolean nearWall(boolean[] wall, int x, int y) {
         for (int oy = Math.max(0, y - 1); oy <= Math.min(this.h - 1, y + 1); oy++) {
            for (int ox = Math.max(0, x - 1); ox <= Math.min(this.w - 1, x + 1); ox++) {
               if (wall[ox + oy * this.w]) return true;
            }
         }
         return false;
      }

      /** a straight bridge of metal floor between two meteors, laid over open space only */
      void bridge(byte[] kind, float x1, float y1, float x2, float y2, int half) {
         int lx = (int)Math.min(x1, x2) - half - 1, hx = (int)Math.max(x1, x2) + half + 1;
         int ly = (int)Math.min(y1, y2) - half - 1, hy = (int)Math.max(y1, y2) + half + 1;
         float vx = x2 - x1, vy = y2 - y1, len2 = vx * vx + vy * vy;
         if (len2 < 1.0F) return;
         for (int y = Math.max(0, ly); y <= Math.min(this.h - 1, hy); y++) {
            for (int x = Math.max(0, lx); x <= Math.min(this.w - 1, hx); x++) {
               int i = x + y * this.w;
               float t = Mathf.clamp(((x - x1) * vx + (y - y1) * vy) / len2);
               float px = x1 + vx * t, py = y1 + vy * t;
               float away = Mathf.dst(x, y, px, py);
               if (away <= half + 1.5F) this.way[i] = true;
               if (kind[i] != 1 && away <= half + 0.5F) {
                  kind[i] = 2;
                  this.floor[i] = Blocks.metalFloor;
               }
            }
         }
      }
   }
}

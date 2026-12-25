package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;

/**
 * Soft brushes for the anomalies: everything fades out to nothing at its edges, there are no hard circles or cut lines.
 * They take the blending and the layer set before the call, but not Draw.color(): the colour and the opacity are arguments.
 */
public final class AnomalyDraw {
   static final Color a = new Color(), b = new Color();
   static final int MAX = 40;
   static final float[] px = new float[MAX], py = new float[MAX], pw = new float[MAX], pa = new float[MAX];
   static int points;

   private AnomalyDraw() {
   }

   static float pack(Color c, float alpha) {
      return b.set(c).a(Mathf.clamp(alpha)).toFloatBits();
   }

   /** a round glow, brightest in the middle */
   public static void glow(float x, float y, float r, Color c, float alpha) {
      if (alpha < 0.004F || r <= 0.05F) return;
      int sides = Mathf.clamp((int)(r * 1.6F), 8, 40) / 2 * 2;
      if (r < 4.0F) {
         Fill.light(x, y, sides, r, a.set(c).a(Mathf.clamp(alpha)), b.set(c).a(0.0F));
      } else {
         // two cones make a round falloff instead of a pointed one
         Fill.light(x, y, sides, r, a.set(c).a(Mathf.clamp(alpha * 0.55F)), b.set(c).a(0.0F));
         Fill.light(x, y, sides, r * 0.55F, a.set(c).a(Mathf.clamp(alpha * 0.55F)), b.set(c).a(0.0F));
      }
   }

   /** a ring of radius r, soft to both sides; w is how far it reaches to each side */
   public static void ring(float x, float y, float r, float w, Color c, float alpha) {
      if (alpha < 0.004F || r <= 0.05F) return;
      int n = Mathf.clamp((int)(r * 2.2F), 20, 60);
      float on = pack(c, alpha), off = pack(c, 0.0F);
      float in = Math.max(r - w, 0.0F), out = r + w;
      float c0 = 1.0F, s0 = 0.0F;
      for (int i = 1; i <= n; i++) {
         float ang = 360.0F * i / n, c1 = Mathf.cosDeg(ang), s1 = Mathf.sinDeg(ang);
         Fill.quad(x + c0 * in, y + s0 * in, off, x + c0 * r, y + s0 * r, on, x + c1 * r, y + s1 * r, on, x + c1 * in, y + s1 * in, off);
         Fill.quad(x + c0 * r, y + s0 * r, on, x + c0 * out, y + s0 * out, off, x + c1 * out, y + s1 * out, off, x + c1 * r, y + s1 * r, on);
         c0 = c1;
         s0 = s1;
      }
   }

   /** a ribbon through any points: begin(), point() for each one (w: half width, alpha: opacity there), end() */
   public static void begin() {
      points = 0;
   }

   public static void point(float x, float y, float w, float alpha) {
      if (points >= MAX) return;
      px[points] = x;
      py[points] = y;
      pw[points] = w;
      pa[points++] = alpha;
   }

   public static void end(Color c) {
      if (points < 2) return;
      float off = pack(c, 0.0F);
      float ox = 0.0F, oy = 0.0F, on0 = 0.0F;
      for (int i = 0; i < points; i++) {
         int p = Math.max(i - 1, 0), q = Math.min(i + 1, points - 1);
         float dx = px[q] - px[p], dy = py[q] - py[p], len = (float)Math.sqrt(dx * dx + dy * dy);
         if (len < 0.0001F) len = 1.0F;
         float nx = -dy / len * pw[i], ny = dx / len * pw[i], on = pack(c, pa[i]);
         if (i > 0) {
            int k = i - 1;
            Fill.quad(px[k], py[k], on0, px[k] + ox, py[k] + oy, off, px[i] + nx, py[i] + ny, off, px[i], py[i], on);
            Fill.quad(px[k], py[k], on0, px[k] - ox, py[k] - oy, off, px[i] - nx, py[i] - ny, off, px[i], py[i], on);
         }
         ox = nx;
         oy = ny;
         on0 = on;
      }
   }

   /** a spiral ribbon: from radius r0 at the angle from to radius r1 after sweep degrees; thin and clear at both ends */
   public static void arc(float x, float y, float r0, float r1, float from, float sweep, float w, Color c, float alpha) {
      orbit(x, y, r0, r1, 1.0F, 0.0F, from, sweep, w, c, alpha);
   }

   /** the same on a flattened (squash) and turned (tilt) circle */
   public static void orbit(float x, float y, float r0, float r1, float squash, float tilt, float from, float sweep, float w, Color c, float alpha) {
      if (alpha < 0.004F) return;
      int n = Mathf.clamp((int)(Math.abs(sweep) / 11.0F), 6, MAX - 1);
      float ct = Mathf.cosDeg(tilt), st = Mathf.sinDeg(tilt);
      begin();
      for (int i = 0; i <= n; i++) {
         float k = (float)i / n, ang = from + sweep * k, r = r0 + (r1 - r0) * k;
         float lx = Mathf.cosDeg(ang) * r, ly = Mathf.sinDeg(ang) * r * squash;
         float t = (float)Math.sin(Math.PI * k);
         point(x + lx * ct - ly * st, y + lx * st + ly * ct, w * (0.25F + 0.75F * t), alpha * t);
      }
      end(c);
   }

   /** a spark: a bright head at x, y and a tail of the given length behind it; angle is where it flies */
   public static void streak(float x, float y, float angle, float len, float w, Color c, float alpha) {
      if (alpha < 0.004F) return;
      float dx = Mathf.cosDeg(angle), dy = Mathf.sinDeg(angle);
      begin();
      point(x + dx * w, y + dy * w, w * 0.2F, 0.0F);
      point(x, y, w, alpha);
      point(x - dx * len * 0.4F, y - dy * len * 0.4F, w * 0.6F, alpha * 0.45F);
      point(x - dx * len, y - dy * len, w * 0.1F, 0.0F);
      end(c);
   }

   /** a beam of light through x, y, len to each side */
   public static void ray(float x, float y, float angle, float len, float w, Color c, float alpha) {
      if (alpha < 0.004F) return;
      float dx = Mathf.cosDeg(angle) * len, dy = Mathf.sinDeg(angle) * len;
      begin();
      point(x - dx, y - dy, 0.05F, 0.0F);
      point(x - dx * 0.3F, y - dy * 0.3F, w * 0.5F, alpha * 0.4F);
      point(x, y, w, alpha);
      point(x + dx * 0.3F, y + dy * 0.3F, w * 0.5F, alpha * 0.4F);
      point(x + dx, y + dy, 0.05F, 0.0F);
      end(c);
   }
}
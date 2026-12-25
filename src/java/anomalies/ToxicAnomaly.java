package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.StatusEffects;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;

public class ToxicAnomaly extends Anomaly {
   static final Color sludge = Color.valueOf("2f7a1c");
   static final Color green = Color.valueOf("8cff3f");
   static final Color pale = Color.valueOf("d4ff8f");
   static final Color rim = Color.valueOf("153a0c");
   static final Color mid = Color.valueOf("4fae2a");
   static final float STATUS_TIME = 300.0F;
   static final float HALF = 16.0F;
   static final float K = 3.5555556F;
   static final float SCAN = 19.5F;
   float scanTimer;

   public ToxicAnomaly() {
      this.tileRadius = 3;
   }

   public Color color() {
      return green;
   }

   public void update() {
      this.scanTimer += Time.delta;
      if (this.scanTimer >= 4.0F && this.fade() > 0.3F) {
         this.scanTimer = 0.0F;
         Units.nearby(this.x - 19.5F, this.y - 19.5F, 39.0F, 39.0F, this::poison);
      }

   }

   void poison(Unit var1) {
      if (var1.isValid() && !var1.isFlying()) {
         if (!(Math.abs(var1.x - this.x) > 16.0F) && !(Math.abs(var1.y - this.y) > 16.0F)) {
            var1.apply(StatusEffects.corroded, 300.0F);
         }
      }
   }

   static float hash(int var0) {
      double var1 = Math.sin((double)var0 * 12.9898) * 43758.5453;
      return (float)(var1 - Math.floor(var1));
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, 14.0F, this.fade(), AnomalyShaders.TOXIC, 9.0F); // on the floor, under blocks like the puddle itself
      float f = this.fade();
      float t = Time.time;
      Draw.blend();
      Draw.z(Layer.scorch - 1.0F); // on the floor: below decals, shadows, static walls and every block
      // a stain around, the dark edge of the puddle, the sludge itself
      AnomalyDraw.glow(this.x, this.y, 29.0F, green, 0.28F * f);
      this.blob(1.6F, rim, f, t);
      this.blob(0.0F, sludge, f, t);
      this.blob(-3.4F, mid, 0.55F * f, t);

      // light from the depth
      AnomalyDraw.glow(this.x, this.y, 15.0F + 1.2F * Mathf.sin(t * 0.07F), green, 0.95F * f);
      AnomalyDraw.glow(this.x, this.y, 7.0F, pale, 0.55F * f);

      // slow streams in the sludge
      for (int i = 0; i < 5; i++) {
         float dir = i % 2 == 0 ? 1.0F : -1.0F;
         AnomalyDraw.arc(this.x, this.y, 12.5F - i * 1.7F, 10.5F - i * 1.7F, i * 80.0F + t * 0.5F * dir, 140.0F, 0.9F, i % 2 == 0 ? pale : green, 0.55F * f);
      }

      // bubbles swell, shine and burst into a ring
      for (int i = 0; i < 9; i++) {
         float clock = t * (0.009F + 0.006F * hash(i + 3)) + hash(i + 7);
         int turn = (int)clock;
         float k = clock - turn;
         float a = hash(i * 7 + turn * 31) * 360.0F, d = 12.0F * (float)Math.sqrt(hash(i * 5 + turn * 17));
         float px = this.x + Mathf.cosDeg(a) * d, py = this.y + Mathf.sinDeg(a) * d;
         float size = 1.4F + 2.2F * hash(i + 11);
         if (k < 0.8F) {
            float r = size * Mathf.clamp(k * 1.6F + 0.15F);
            float al = f * Mathf.clamp(k * 6.0F);
            Draw.color(rim, 0.55F * al);
            Fill.circle(px, py - 0.4F, r + 0.5F);
            Draw.color(green, 0.9F * al);
            Fill.circle(px, py, r);
            AnomalyDraw.glow(px - r * 0.2F, py + r * 0.25F, r, pale, al);
            Draw.color(Color.white, 0.9F * al);
            Fill.circle(px - r * 0.35F, py + r * 0.4F, r * 0.22F);
         } else {
            float b = (k - 0.8F) / 0.2F;
            AnomalyDraw.ring(px, py, size * (1.0F + b * 1.1F), 0.7F, pale, f * (1.0F - b));
         }
      }

      Draw.z(Layer.scorch - 0.5F); // the rising fumes too: everything of the toxic is under the blocks

      for (int i = 0; i < 9; i++) {
         float k = (t * 0.005F + hash(i + 20)) % 1.0F;
         float px = this.x + (hash(i + 30) - 0.5F) * 18.0F + Mathf.sin(t * 0.03F + (float)i * 2.1F) * 8.0F * k;
         float py = this.y + k * 50.0F;
         AnomalyDraw.glow(px, py, 8.0F + k * 14.0F, i % 2 == 0 ? green : mid, Mathf.clamp(k * 8.0F) * (1.0F - k) * 0.4F * f);
      }
      for (int i = 0; i < 12; i++) {
         float k = (t * (0.006F + 0.005F * hash(i + 50)) + hash(i + 60)) % 1.0F;
         float px = this.x + (hash(i + 70) - 0.5F) * 24.0F + Mathf.sin(t * 0.05F + i * 1.3F) * 3.0F;
         AnomalyDraw.glow(px, this.y + (hash(i + 80) - 0.5F) * 14.0F + k * 30.0F, 1.5F, pale, Mathf.clamp(k * 6.0F) * (1.0F - k) * f);
      }

      Drawf.light(this.x, this.y, 78.22222F, green, 0.35F * f);
      Draw.reset();
   }

   /** the outline of the puddle: slowly swelling lobes; grow makes it bigger or smaller */
   void blob(float grow, Color c, float alpha, float t) {
      Draw.color(c, alpha);
      int n = 60;
      float lx = 0.0F, ly = 0.0F;
      for (int i = 0; i <= n; i++) {
         float a = 360.0F * i / n;
         float r = 15.2F + 0.9F * Mathf.sinDeg(a * 5.0F + t * 0.5F) + 0.8F * Mathf.sinDeg(a * 2.0F - t * 0.8F) + 0.6F * Mathf.sinDeg(a * 7.0F + t * 1.1F) + grow;
         float px = this.x + Mathf.cosDeg(a) * r, py = this.y + Mathf.sinDeg(a) * r;
         if (i > 0) Fill.tri(this.x, this.y, lx, ly, px, py);
         lx = px;
         ly = py;
      }
   }
}

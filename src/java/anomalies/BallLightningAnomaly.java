package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.util.Time;
import java.util.ArrayList;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;

public class BallLightningAnomaly extends Anomaly {
   static final Color glow = Color.valueOf("ffd21f");
   static final Color body = Color.valueOf("ffe95e");
   static final Color core = Color.valueOf("fff8d0");
   static final float damage = 150.0F;
   static final float interval = 40.0F;
   static final float strikeTime = 14.0F;
   static final int MAXB = 9;
   final float s;
   final int R;
   final float half;
   float cd;
   float act;
   int salt;
   final float[] sx;
   final float[] sy;
   final float[] st;
   final int[] sd;
   static final float[] SW = new float[]{4.5F, 2.6F, 1.5F, 0.8F};
   static final float[] AL = new float[]{0.12F, 0.3F, 0.7F, 1.0F};

   public BallLightningAnomaly() {
      this(1.0F);
   }

   public BallLightningAnomaly(float var1) {
      this.cd = 20.0F;
      this.sx = new float[9];
      this.sy = new float[9];
      this.st = new float[9];
      this.sd = new int[9];
      this.s = var1;
      this.R = Math.max(1, Math.round(var1));
      this.half = ((float)this.R + 0.5F) * 8.0F;
      this.tileRadius = Math.max(2, this.R + 1);
   }

   public Color color() {
      return glow;
   }

   public void update() {
      for(int var1 = 0; var1 < 9; ++var1) {
         if (this.st[var1] > 0.0F) {
            float[] var10000 = this.st;
            var10000[var1] -= Time.delta;
         }
      }

      this.act = Math.max(0.0F, this.act - Time.delta / 60.0F);
      this.cd -= Time.delta;
      if (!(this.cd > 0.0F)) {
         int var11 = Math.round(this.x / 8.0F);
         int var2 = Math.round(this.y / 8.0F);
         boolean var3 = Vars.world.build(var11, var2) != null;
         if (!var3) {
            boolean[] var4 = new boolean[]{false};
            Units.nearby((float)var11 * 8.0F - 4.0F, (float)var2 * 8.0F - 4.0F, 8.0F, 8.0F, (var1x) -> {
               if (var1x.isValid()) {
                  var4[0] = true;
               }

            });
            var3 = var4[0];
         }

         if (!var3) {
            this.cd = 5.0F;
         } else {
            this.act = 1.0F;
            ArrayList var12 = new ArrayList();
            Units.nearby((float)var11 * 8.0F - this.half, (float)var2 * 8.0F - this.half, this.half * 2.0F, this.half * 2.0F, (var1x) -> {
               if (var1x.isValid()) {
                  var12.add(var1x);
               }

            });

            for(int var5 = -this.R; var5 <= this.R; ++var5) {
               for(int var6 = -this.R; var6 <= this.R; ++var6) {
                  Building var7 = Vars.world.build(var11 + var5, var2 + var6);
                  if (var7 != null && !var12.contains(var7)) {
                     var12.add(var7);
                  }
               }
            }

            if (var12.isEmpty()) {
               this.cd = 5.0F;
            } else {
               this.cd = 40.0F;
               int var13 = Math.min(var12.size(), (1 + Mathf.random(2)) * this.R);

               for(int var14 = 0; var14 < var13; ++var14) {
                  Object var15 = var12.remove(Mathf.random(var12.size() - 1));
                  float var8;
                  float var9;
                  if (var15 instanceof Building) {
                     Building var10 = (Building)var15;
                     var8 = var10.x;
                     var9 = var10.y;
                     var10.damage(150.0F);
                  } else {
                     Unit var16 = (Unit)var15;
                     var8 = var16.x;
                     var9 = var16.y;
                     var16.damagePierce(150.0F);
                  }

                  this.sx[var14] = var8;
                  this.sy[var14] = var9;
                  this.st[var14] = 14.0F;
                  this.sd[var14] = this.salt += 977;
               }

            }
         }
      }
   }

   static float hash(int var0) {
      double var1 = Math.sin((double)var0 * 12.9898) * 43758.5453;
      return (float)(var1 - Math.floor(var1));
   }

   void bolt(float var1, float var2, float var3, float var4, int var5, float var6, float var7) {
      float var8 = var3 - var1;
      float var9 = var4 - var2;
      float var10 = (float)Math.sqrt((double)(var8 * var8 + var9 * var9));
      if (!(var10 < 0.01F)) {
         float var11 = -var9 / var10;
         float var12 = var8 / var10;
         float var13 = (float)Math.atan2((double)var9, (double)var8);
         int var14 = Math.max(4, (int)(var10 / 5.0F));
         float var15 = var1;
         float var16 = var2;

         for(int var17 = 1; var17 <= var14; ++var17) {
            float var18 = (float)var17 / (float)var14;
            float var19 = var17 == var14 ? 0.0F : (hash(var5 + var17 * 7) - 0.5F) * 2.0F * var6;
            float var20 = var1 + var8 * var18 + var11 * var19;
            float var21 = var2 + var9 * var18 + var12 * var19;
            float var22 = var7 * (0.15F + 0.85F * (float)Math.sin(Math.PI * (double)((float)var17 - 0.5F) / (double)var14));
            Lines.stroke(var22);
            Lines.line(var15, var16, var20, var21);
            if (var17 > 1 && var17 < var14 && hash(var5 + var17 * 31) > 0.72F) {
               float var23 = var13 + (hash(var5 + var17 * 5) > 0.5F ? 0.9F : -0.9F) + (hash(var5 + var17 * 3) - 0.5F) * 0.5F;
               float var24 = var10 / (float)var14 * (1.5F + hash(var5 + var17 * 11) * 1.5F);
               Lines.stroke(var22 * 0.6F);
               Lines.line(var20, var21, var20 + (float)Math.cos((double)var23) * var24, var21 + (float)Math.sin((double)var23) * var24);
            }

            var15 = var20;
            var16 = var21;
         }

      }
   }

   /** a bolt of lightning: a soft wide glow, a yellow body and a white-hot thread, with thin side branches */
   void layered(float x1, float y1, float x2, float y2, int seed, float spread, float alpha) {
      float dx = x2 - x1, dy = y2 - y1, len = (float)Math.sqrt((double)(dx * dx + dy * dy));
      if (len < 0.01F || alpha <= 0.0F) return;
      float nx = -dy / len, ny = dx / len;
      int n = Mathf.clamp((int)(len / 3.5F), 5, 36);
      for (int layer = 0; layer < 3; layer++) {
         float w = layer == 0 ? 3.6F : (layer == 1 ? 1.5F : 0.7F);
         float al = alpha * (layer == 0 ? 0.35F : (layer == 1 ? 0.75F : 1.0F));
         Color c = layer == 0 ? glow : (layer == 1 ? body : core);
         AnomalyDraw.begin();
         AnomalyDraw.point(x1, y1, w, al);
         for (int i = 1; i <= n; i++) {
            float k = (float)i / n, off = i == n ? 0.0F : this.sway(seed, i, spread);
            AnomalyDraw.point(x1 + dx * k + nx * off, y1 + dy * k + ny * off, w * (1.0F - 0.65F * k), al * (1.0F - 0.35F * k));
         }
         AnomalyDraw.end(c);

         for (int i = 2; i < n; i++) {
            if (hash(seed + i * 31) < 0.78F) continue;
            float k = (float)i / n, off = this.sway(seed, i, spread);
            float bx = x1 + dx * k + nx * off, by = y1 + dy * k + ny * off;
            float a = Mathf.angle(dx, dy) + (hash(seed + i * 5) > 0.5F ? 45.0F : -45.0F) + (hash(seed + i * 3) - 0.5F) * 30.0F;
            float bl = Math.min(len * 0.35F, 4.0F + hash(seed + i * 11) * 6.0F);
            float kink = (hash(seed + i * 13) - 0.5F) * 50.0F;
            float mx = bx + Mathf.cosDeg(a) * bl * 0.5F, my = by + Mathf.sinDeg(a) * bl * 0.5F;
            AnomalyDraw.begin();
            AnomalyDraw.point(bx, by, w * 0.6F, al * 0.8F);
            AnomalyDraw.point(mx, my, w * 0.45F, al * 0.6F);
            AnomalyDraw.point(mx + Mathf.cosDeg(a + kink) * bl * 0.5F, my + Mathf.sinDeg(a + kink) * bl * 0.5F, w * 0.1F, 0.0F);
            AnomalyDraw.end(c);
         }
      }
   }

   float sway(int seed, int i, float spread) {
      return (hash(seed + i * 7) - 0.5F) * 2.0F * spread;
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, this.half, this.fade(), AnomalyShaders.BALL, 88.0F);
      // it strikes what stands on its tile, so the picture sits in the middle of that tile
      this.drawBall((float)Math.round(this.x / 8.0F) * 8.0F, (float)Math.round(this.y / 8.0F) * 8.0F, this.fade());
   }

   /** the ball: a halo, plasma loops running round a white-hot core, sparks and lightning; also used by the turrets' balls */
   void drawBall(float x, float y, float f) {
      float t = Time.time, s = this.s, act = this.act, calm = 1.0F - act;
      float beat = 0.93F + 0.07F * Mathf.sin(t * 0.08F);
      float flicker = 0.85F + 0.15F * Mathf.sin(t * 0.3F);
      int frame = (int)(t / (act > 0.5F ? 3.0F : 9.0F));
      float flash = 0.7F + 0.3F * calm + (0.3F - 0.3F * calm) * hash(frame * 7 + 1);
      float power = 0.45F + 0.55F * act;
      Draw.blend(Blending.additive);
      AnomalyDraw.glow(x, y, (21.0F + 7.0F * act) * s * beat, glow, (0.3F + 0.25F * act) * f * flicker);
      AnomalyDraw.glow(x, y, 11.0F * s * beat, body, (0.45F + 0.3F * act) * f);

      // plasma loops, each on its own tilted circle
      for (int i = 0; i < 6; i++) {
         float dir = i % 2 == 0 ? 1.0F : -1.0F;
         float r = (6.0F + i * 0.6F) * s * beat;
         AnomalyDraw.orbit(x, y, r, r, 0.35F + 0.1F * (i % 3), i * 60.0F + t * 0.35F * dir, i * 137.0F + t * dir * (4.0F + i * 0.5F), 210.0F,
            (i % 3 == 0 ? 1.5F : 1.0F) * s, i % 3 == 0 ? glow : (i % 3 == 1 ? body : core), (0.6F + 0.3F * act) * f);
      }

      AnomalyDraw.glow(x, y, 6.0F * s * beat, core, 0.95F * f);
      AnomalyDraw.glow(x, y, 3.4F * s * beat, Color.white, f);

      // sparks thrown off the ball
      for (int i = 0; i < 9; i++) {
         float k = (t * (0.009F + hash(i * 5 + 2) * 0.012F) + hash(i * 3)) % 1.0F;
         int turn = (int)(t * (0.009F + hash(i * 5 + 2) * 0.012F) + hash(i * 3));
         float a = hash(i * 17 + turn * 29) * 360.0F + k * 50.0F;
         float r = (5.0F + 14.0F * k) * s;
         AnomalyDraw.streak(x + Mathf.cosDeg(a) * r, y + Mathf.sinDeg(a) * r, a, 3.5F * s * (1.0F - k * 0.5F), 0.8F * s, i % 2 == 0 ? core : glow, Mathf.clamp(k * 6.0F) * (1.0F - k) * f);
      }

      for (int i = 0; i < 6; i++) {
         int seed = frame * 31 + i * 211;
         if (hash(seed) < 0.25F) continue;
         float on = i < 2 ? 1.0F : act;
         if (on < 0.05F) continue;
         float a = hash(seed + 1) * ((float)Math.PI * 2F);
         float len = (9.0F + hash(seed + 2) * 11.0F) * (0.6F + 0.4F * act) * s;
         this.layered(x, y, x + (float)Math.cos((double)a) * len, y + (float)Math.sin((double)a) * len, seed + 5, 3.5F, f * flash * power * on);
      }

      for (int i = 0; i < 9; i++) {
         if (this.st[i] <= 0.0F) continue;
         float k = this.st[i] / 14.0F;
         this.layered(x, y, this.sx[i], this.sy[i], this.sd[i] + frame * 13, 6.0F * s, f * flash * Math.min(1.0F, k * 1.5F));
         AnomalyDraw.glow(this.sx[i], this.sy[i], 11.0F * k, glow, 0.8F * k * f);
         AnomalyDraw.glow(this.sx[i], this.sy[i], 4.5F * k, core, k * f);
         AnomalyDraw.ring(this.sx[i], this.sy[i], 9.0F * (1.0F - k) + 1.0F, 1.2F, body, 0.6F * k * f);
      }

      Draw.blend();
      Drawf.light(x, y, 34.0F * s, glow, (0.4F + 0.25F * act) * f);
      Draw.reset();
   }
}

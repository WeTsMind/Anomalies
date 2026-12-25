package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import java.util.Objects;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;

public class VortexAnomaly extends Anomaly {
   static final float R = 32.0F;
   static final float SPIRAL_TICKS = 100.0F;
   static final int DEBRIS = 44;
   static final int BLOB = 14;
   static final Color gray = Color.valueOf("cfd2d6");
   static final Color light = Color.valueOf("f2f3f5");
   static final Color dark = Color.valueOf("7d8087");
   static final Color sand = Color.valueOf("d6bb80");
   final float[] dPh = new float[44];
   final float[] dAng = new float[44];
   final float[] dSp = new float[44];
   final float[] dSz = new float[44];
   final boolean[] dSand = new boolean[44];
   Unit target;
   float startR;
   float phase;
   float angle;

   public VortexAnomaly() {
      this.tileRadius = 2;

      for(int var1 = 0; var1 < 44; ++var1) {
         this.dPh[var1] = Mathf.random();
         this.dAng[var1] = Mathf.random(360.0F);
         this.dSp[var1] = Mathf.random(0.7F, 1.4F);
         this.dSz[var1] = Mathf.random(1.0F, 2.4F);
         this.dSand[var1] = Mathf.chance((double)0.5F);
      }

   }

   public Color color() {
      return gray;
   }

   public void update() {
      if (this.target != null) {
         if (!this.target.isValid()) {
            this.target = null;
         } else {
            this.phase += Time.delta / 100.0F;
            this.angle += (5.0F + 28.0F * this.phase) * Time.delta;
            float var3 = this.startR * Mathf.pow(Math.max(1.0F - this.phase, 0.0F), 1.3F);
            this.target.set(this.x + Mathf.cosDeg(this.angle) * var3, this.y + Mathf.sinDeg(this.angle) * var3);
            this.target.vel.setZero();
            Unit var5 = this.target;
            var5.rotation += 20.0F * Time.delta;
            if (this.phase >= 1.0F) {
               float var4 = Mathf.random(360.0F);
               this.target.set(this.x + Mathf.cosDeg(var4) * 4.0F, this.y + Mathf.sinDeg(var4) * 4.0F);
               this.target.vel.trns(var4, 14.0F);
               this.target.damagePierce(20.0F);
               AnomalyFx.pulse.at(this.x, this.y, 40.0F, light);
               this.target = null;
               this.dead = true;
            }

         }
      } else {
         AnomalyManager.tmp.clear();
         float var10000 = this.x - 32.0F - 16.0F;
         float var10001 = this.y - 32.0F - 16.0F;
         Seq var10004 = AnomalyManager.tmp;
         Objects.requireNonNull(var10004);
         Units.nearby(var10000, var10001, 96.0F, 96.0F, var10004::add);

         for(Unit var2 : AnomalyManager.tmp) {
            if (var2.isValid() && var2.within(this.x, this.y, 32.0F)) {
               this.target = var2;
               this.startR = Math.max(var2.dst(this.x, this.y), 6.0F);
               this.angle = Angles.angle(this.x, this.y, var2.x, var2.y);
               this.phase = 0.0F;
               break;
            }
         }

      }
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, 34.0F, this.fade(), AnomalyShaders.VORTEX, 88.0F);
      float f = this.fade();
      float t = Time.time;
      // a haze of dust
      AnomalyDraw.glow(this.x, this.y, 35.0F, gray, 0.22F * f);
      AnomalyDraw.glow(this.x, this.y, 19.0F, dark, 0.4F * f);

      // the arms wind inwards, everything turns the same way as a caught unit
      for (int i = 0; i < 6; i++) {
         float from = i * 60.0F + t * 2.4F;
         AnomalyDraw.arc(this.x, this.y, 32.0F, 3.0F, from, 250.0F, 4.2F, i % 3 == 2 ? sand : gray, 0.34F * f);
         AnomalyDraw.arc(this.x, this.y, 29.0F, 3.0F, from + 12.0F, 230.0F, 1.2F, light, 0.6F * f);
      }

      for (int i = 0; i < 44; i++) {
         float k = (t * 0.006F * this.dSp[i] + this.dPh[i]) % 1.0F;
         float r = 3.0F + 29.0F * (1.0F - k);
         float a = this.dAng[i] + k * 420.0F + t * 0.8F;
         float al = f * Mathf.clamp(k * 6.0F) * Mathf.clamp((1.0F - k) * 3.0F);
         float px = this.x + Mathf.cosDeg(a) * r, py = this.y + Mathf.sinDeg(a) * r;
         float size = this.dSz[i] * (0.5F + (1.0F - k) * 0.6F);
         Color c = this.dSand[i] ? sand : dark;
         // the trail follows the circle the piece flies on
         AnomalyDraw.begin();
         for (int n = 0; n <= 4; n++) {
            float b = a - n * (4.0F + 6.0F * k);
            float br = r + n * 0.35F;
            AnomalyDraw.point(this.x + Mathf.cosDeg(b) * br, this.y + Mathf.sinDeg(b) * br, size * 0.8F * (1.0F - n / 5.0F), al * 0.45F * (1.0F - n / 4.0F));
         }
         AnomalyDraw.end(c);
         Draw.color(c, al);
         if (this.dSand[i]) {
            Fill.circle(px, py, size * 0.6F);
         } else {
            Fill.square(px, py, size, a * 2.0F);
            Draw.color(gray, al);
            Fill.square(px - size * 0.15F, py + size * 0.2F, size * 0.55F, a * 2.0F);
         }
      }

      // the eye
      AnomalyDraw.glow(this.x, this.y, 12.0F, dark, 0.85F * f);
      for (int i = 0; i < 5; i++) {
         AnomalyDraw.arc(this.x, this.y, 10.0F, 2.5F, i * 72.0F + t * 7.0F, 220.0F, 1.7F, i % 2 == 0 ? light : gray, 0.85F * f);
      }
      AnomalyDraw.glow(this.x, this.y, 6.0F + Mathf.absin(t, 7.0F, 1.5F), light, 0.95F * f);
      Drawf.light(this.x, this.y, 40.0F, gray, 0.3F * f);
      Draw.reset();
   }
}

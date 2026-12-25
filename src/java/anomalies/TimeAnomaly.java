package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import java.util.Objects;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;

public class TimeAnomaly extends Anomaly {
   static final float R = 9.0F;
   static final int CR = 9;
   static final int PTS = 5;
   static final int HOLE = 12;
   static final Color green = Color.valueOf("b4ffb0");
   static final Color glass = Color.valueOf("b9e2cf");
   final float[][] cx = new float[9][6];
   final float[][] cy = new float[9][6];
   final float[] hx = new float[12];
   final float[] hy = new float[12];
   public float cooldown;

   public TimeAnomaly() {
      this.tileRadius = 1;
      this.rotation = Mathf.random(360.0F);

      for(int var1 = 0; var1 < 9; ++var1) {
         float var2 = (float)var1 * 40.0F + Mathf.range(10.0F);

         for(int var3 = 1; var3 <= 5; ++var3) {
            var2 += Mathf.range(14.0F);
            float var4 = 2.5F + (float)var3 * 2.3F + Mathf.range(0.8F);
            this.cx[var1][var3] = Mathf.cosDeg(var2) * var4;
            this.cy[var1][var3] = Mathf.sinDeg(var2) * var4;
         }
      }

      for(int var5 = 0; var5 < 12; ++var5) {
         float var6 = (float)var5 * 30.0F;
         float var7 = Mathf.random(2.2F, 4.6F);
         this.hx[var5] = Mathf.cosDeg(var6) * var7;
         this.hy[var5] = Mathf.sinDeg(var6) * var7;
      }

   }

   public Color color() {
      return green;
   }

   public void update() {
      if (!(this.cooldown <= 0.0F)) {
         this.cooldown -= Time.delta;
      } else {
         AnomalyManager.tmp.clear();
         float var10000 = this.x - 9.0F - 20.0F;
         float var10001 = this.y - 9.0F - 20.0F;
         Seq var10004 = AnomalyManager.tmp;
         Objects.requireNonNull(var10004);
         Units.nearby(var10000, var10001, 58.0F, 58.0F, var10004::add);

         for(Unit var2 : AnomalyManager.tmp) {
            if (var2.isValid() && var2.within(this.x, this.y, 9.0F + var2.hitSize / 3.0F)) {
               AnomalyManager.rollback(var2);
               this.cooldown = 120.0F;
            }
         }

      }
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, 12.0F, this.fade(), AnomalyShaders.TIME, 88.0F);
      float f = this.fade();
      float t = Time.time;
      float beat = 0.7F + Mathf.absin(t, 16.0F, 0.3F);
      Draw.blend(Blending.additive);
      AnomalyDraw.glow(this.x, this.y, 22.0F, green, 0.3F * f * beat);
      Draw.blend();

      for (int i = 0; i < 9; i++) {
         int j = (i + 1) % 9;
         Draw.color(glass, (i % 2 == 0 ? 0.16F : 0.07F) * f);
         Fill.tri(this.x, this.y, this.wx(this.cx[i][5], this.cy[i][5]), this.wy(this.cx[i][5], this.cy[i][5]), this.wx(this.cx[j][5], this.cy[j][5]), this.wy(this.cx[j][5], this.cy[j][5]));
      }

      Draw.blend(Blending.additive);

      // a dial around it: the marks and the bright sweep go backwards
      AnomalyDraw.ring(this.x, this.y, 15.5F, 1.1F, green, 0.4F * f * beat);
      for (int i = 0; i < 12; i++) {
         float a = i * 30.0F - t * 0.12F;
         boolean big = i % 3 == 0;
         float r = 15.5F;
         AnomalyDraw.ray(this.x + Mathf.cosDeg(a) * r, this.y + Mathf.sinDeg(a) * r, a, big ? 3.0F : 1.8F, big ? 1.0F : 0.7F, big ? Color.white : green, 0.85F * f);
      }
      AnomalyDraw.arc(this.x, this.y, 15.5F, 15.5F, -t * 1.6F, 130.0F, 1.7F, Color.white, 0.75F * f);

      // the cracks: wide and bright at the hole, thin and clear at the tips
      for (int layer = 0; layer < 2; layer++) {
         for (int i = 0; i < 9; i++) {
            AnomalyDraw.begin();
            AnomalyDraw.point(this.x, this.y, layer == 0 ? 3.0F : 1.1F, f * beat * (layer == 0 ? 0.5F : 1.0F));
            for (int k = 1; k <= 5; k++) {
               float left = 1.0F - k / 5.0F;
               AnomalyDraw.point(this.wx(this.cx[i][k], this.cy[i][k]), this.wy(this.cx[i][k], this.cy[i][k]),
                  (layer == 0 ? 3.0F : 1.1F) * (0.35F + 0.65F * left), f * beat * (layer == 0 ? 0.5F : 1.0F) * (0.1F + 0.9F * left));
            }
            AnomalyDraw.end(layer == 0 ? green : Color.white);
         }
      }

      Draw.blend();
      Draw.color(Color.black, f);
      for (int i = 0; i < 12; i++) {
         int j = (i + 1) % 12;
         Fill.tri(this.x, this.y, this.wx(this.hx[i], this.hy[i]), this.wy(this.hx[i], this.hy[i]), this.wx(this.hx[j], this.hy[j]), this.wy(this.hx[j], this.hy[j]));
      }

      Draw.blend(Blending.additive);
      for (int layer = 0; layer < 2; layer++) {
         Lines.stroke(layer == 0 ? 2.4F : 0.9F);
         Draw.color(green, f * beat * (layer == 0 ? 0.3F : 1.0F));
         for (int i = 0; i < 12; i++) {
            int j = (i + 1) % 12;
            Lines.line(this.wx(this.hx[i], this.hy[i]), this.wy(this.hx[i], this.hy[i]), this.wx(this.hx[j], this.hy[j]), this.wy(this.hx[j], this.hy[j]));
         }
      }

      // the hands, running backwards
      this.hand(-t * 2.4F, 11.0F, 0.8F, Color.white, f);
      this.hand(-t * 0.2F, 7.0F, 1.1F, green, f);
      AnomalyDraw.glow(this.x, this.y, 2.2F, Color.white, f);

      // splinters of glass drawn back into it
      for (int i = 0; i < 10; i++) {
         float k = (t * 0.005F + i * 0.1F) % 1.0F;
         float a = i * 137.5F - k * 150.0F;
         float r = 21.0F - 13.0F * k;
         Draw.color(i % 2 == 0 ? glass : Color.white, 0.8F * f * Mathf.clamp(k * 5.0F) * (1.0F - k));
         Fill.square(this.x + Mathf.cosDeg(a) * r, this.y + Mathf.sinDeg(a) * r, 0.5F + 0.4F * (i % 3), a * 2.0F + t * 3.0F);
      }

      Draw.blend();
      Drawf.light(this.x, this.y, 40.0F, green, 0.4F * f * beat);
      Draw.reset();
   }

   void hand(float angle, float len, float w, Color c, float alpha) {
      float dx = Mathf.cosDeg(angle), dy = Mathf.sinDeg(angle);
      AnomalyDraw.begin();
      AnomalyDraw.point(this.x - dx * 1.5F, this.y - dy * 1.5F, w * 0.6F, alpha * 0.6F);
      AnomalyDraw.point(this.x, this.y, w, alpha);
      AnomalyDraw.point(this.x + dx * len * 0.8F, this.y + dy * len * 0.8F, w * 0.8F, alpha);
      AnomalyDraw.point(this.x + dx * len, this.y + dy * len, 0.1F, 0.0F);
      AnomalyDraw.end(c);
   }
}

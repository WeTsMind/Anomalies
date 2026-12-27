package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.StatusEffects;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;

public class FireBurstAnomaly extends Anomaly {
   static final Color deepRed = Color.valueOf("c8230a");
   static final Color orange = Color.valueOf("ff6a1a");
   static final Color amber = Color.valueOf("ffb03a");
   static final Color pale = Color.valueOf("fff1b0");
   static final float HALF = 8.0F;
   static final float R_TOP = 15.0F;
   static final float HOLD = 420.0F;
   /** the fire on the ground: over every block and turret head (Layer.turret = 50), under the ground units (60) */
   static final float GROUND_Z = 55.0F;
   static final int PARTS = 90;
   static final int EMBERS = 16;
   float spin;
   float active;
   float phase;
   float scanTimer;

   public FireBurstAnomaly() {
      this.tileRadius = 1;
   }

   public Color color() {
      return orange;
   }

   public void update() {
      float var1 = this.fade();
      if (this.active > 0.0F) {
         this.active -= Time.delta;
      }

      this.scanTimer += Time.delta;
      if (var1 > 0.9F && this.scanTimer >= 4.0F) {
         this.scanTimer = 0.0F;
         Units.nearby(this.x - 8.0F - 4.0F, this.y - 8.0F - 4.0F, 24.0F, 24.0F, this::scan);
      }

      if (this.spin > 0.4F && var1 > 0.9F) {
         Units.nearby(this.x - 15.0F, this.y - 15.0F, 30.0F, 30.0F, this::burn);
      }

      this.spin = Mathf.lerpDelta(this.spin, this.active > 0.0F ? 1.0F : 0.0F, this.active > 0.0F ? 0.035F : 0.02F);
      if (this.spin < 0.002F) {
         this.spin = 0.0F;
      }

      this.phase += Time.delta * (0.03F + this.spin * 0.16F);
   }

   // Client-side visual-only tick (no burning): update() is not run on clients, so the spin/active
   // animation never reacted to units standing in the fire.
   public void clientUpdate() {
      float var1 = this.fade();
      if (this.active > 0.0F) {
         this.active -= Time.delta;
      }

      this.scanTimer += Time.delta;
      if (var1 > 0.9F && this.scanTimer >= 4.0F) {
         this.scanTimer = 0.0F;
         Units.nearby(this.x - 8.0F - 4.0F, this.y - 8.0F - 4.0F, 24.0F, 24.0F, this::scan);
      }

      this.spin = Mathf.lerpDelta(this.spin, this.active > 0.0F ? 1.0F : 0.0F, this.active > 0.0F ? 0.035F : 0.02F);
      if (this.spin < 0.002F) {
         this.spin = 0.0F;
      }

      this.phase += Time.delta * (0.03F + this.spin * 0.16F);
   }

   void scan(Unit var1) {
      if (var1.isValid() && !var1.isFlying()) {
         if (!(Math.abs(var1.x - this.x) > 9.0F) && !(Math.abs(var1.y - this.y) > 9.0F)) {
            this.active = 420.0F;
         }
      }
   }

   void burn(Unit var1) {
      if (var1.isValid() && !var1.isFlying()) {
         if (!(Mathf.dst(var1.x, var1.y, this.x, this.y) > 15.0F)) {
            var1.apply(StatusEffects.burning, 90.0F);
         }
      }
   }

   static float hash(int var0) {
      double var1 = Math.sin((double)var0 * 12.9898) * 43758.5453;
      return (float)(var1 - Math.floor(var1));
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, 16.0F, this.fade(), AnomalyShaders.FIRE, GROUND_Z);
      float f = this.fade();
      float t = Time.time;
      Draw.z(GROUND_Z);
      Draw.blend(Blending.additive);
      // glowing ground
      float breathe = 0.9F + 0.1F * Mathf.sin(t * 0.06F);
      AnomalyDraw.glow(this.x, this.y, (13.0F + 9.0F * this.spin) * breathe, deepRed, (0.55F + 0.25F * this.spin) * f);
      AnomalyDraw.glow(this.x, this.y, (7.5F + 4.0F * this.spin) * breathe, orange, 0.5F * f);

      // small flames licking up from the spot; they grow when it wakes up
      float idle = f * (1.0F - this.spin * 0.4F);
      this.flames(5, 4.6F, 11.0F + 3.0F * this.spin, 2.6F, idle, t);

      for (int i = 0; i < 16; i++) {
         float k = (t * (0.012F + hash(i + 3) * 0.012F) + hash(i)) % 1.0F;
         float a = hash(i + 20) * ((float)Math.PI * 2F) + Mathf.sin(t * 0.03F + (float)i) * 0.4F;
         float d = (2.0F + hash(i + 40) * 5.5F) * (1.0F - k * 0.3F);
         float px = this.x + Mathf.cos(a) * d + Mathf.sin(t * 0.07F + (float)i * 1.7F) * 0.8F;
         float py = this.y + Mathf.sin(a) * d * 0.8F + k * 9.0F;
         float size = (1.5F - k) * (0.7F + hash(i + 60) * 0.7F);
         if (size <= 0.05F) continue;
         Color c = k < 0.3F ? pale : (k < 0.65F ? amber : orange);
         float al = idle * (1.0F - k * k);
         AnomalyDraw.glow(px, py, size * 3.0F, c, al * 0.5F);
         AnomalyDraw.glow(px, py, size * 1.4F, c, al);
      }

      if (this.spin > 0.001F) {
         float on = this.spin * f;

         // the whirl: its far half is under the units, the near half over them
         for (int half = 0; half < 2; half++) {
            Draw.z(half == 0 ? GROUND_Z : 116.0F);

            for (int i = 0; i < 90; i++) {
               float k = (hash(i * 3 + 1) + t * (0.006F + hash(i + 7) * 0.006F) * (0.5F + on)) % 1.0F;
               float d = (2.5F + 19.0F * k) * (0.8F + hash(i + 11) * 0.35F) * (0.35F + 0.65F * on);
               float dir = i % 5 == 0 ? -0.6F : 1.0F;
               float a = hash(i) * ((float)Math.PI * 2F) + this.phase * dir * (1.6F - k * 0.9F) + k * 2.2F;
               if (half == 1 != Mathf.sin(a) < 0.0F) continue;
               float size = (1.9F - k * 0.9F) * (0.75F + hash(i + 31) * 0.8F);
               float al = on * (k < 0.12F ? k / 0.12F : 1.0F) * (1.0F - Mathf.clamp((k - 0.7F) / 0.3F));
               if (al <= 0.01F) continue;
               Color c = k < 0.25F ? pale : (k < 0.55F ? amber : (k < 0.8F ? orange : deepRed));
               AnomalyDraw.begin();
               for (int n = 0; n <= 4; n++) {
                  float b = a - n * 0.13F * Math.signum(dir);
                  AnomalyDraw.point(this.x + Mathf.cos(b) * d, this.y + Mathf.sin(b) * d * 0.5F - n * 0.15F, size * 1.3F * (n == 0 ? 0.4F : 1.0F - n / 5.0F), n == 0 ? 0.0F : al * 0.9F * (1.0F - n / 4.0F));
               }
               AnomalyDraw.end(c);
               AnomalyDraw.glow(this.x + Mathf.cos(a) * d, this.y + Mathf.sin(a) * d * 0.5F, size * 1.5F, c, al * 0.7F);
            }
         }

         Draw.z(116.0F);
         this.flames(4, 2.6F, 22.0F * on, 2.8F, on * 0.85F, t * 1.4F + 50.0F);

         // sparks flying up
         for (int i = 0; i < 12; i++) {
            float k = (t * (0.014F + hash(i + 80) * 0.012F) + hash(i + 90)) % 1.0F;
            float px = this.x + (hash(i + 70) - 0.5F) * 14.0F + Mathf.sin(t * 0.08F + i * 2.1F) * 2.5F * k;
            AnomalyDraw.streak(px, this.y + k * 30.0F * on, 90.0F + Mathf.sin(t * 0.08F + i * 2.1F) * 20.0F, 3.5F, 0.6F, k < 0.5F ? pale : amber, on * (1.0F - k));
         }
      }

      Draw.blend();
      Drawf.light(this.x, this.y, 24.0F + this.spin * 30.0F, orange, (0.32F + this.spin * 0.4F) * f);
      Draw.reset();
   }

   /** tongues of flame: each one a wavering ribbon, red outside and pale inside */
   void flames(int count, float spread, float height, float width, float alpha, float t) {
      if (alpha < 0.01F || height < 0.5F) return;
      for (int layer = 0; layer < 3; layer++) {
         for (int i = 0; i < count; i++) {
            float bx = count == 1 ? 0.0F : ((float)i / (count - 1) - 0.5F) * 2.0F * spread;
            float len = height * (0.65F + 0.35F * Mathf.sin(t * 0.11F + i * 2.4F)) * (1.0F - 0.35F * Math.abs(bx) / Math.max(spread, 0.1F)) * (1.0F - 0.25F * layer);
            float wide = width * (1.0F - 0.3F * layer);
            AnomalyDraw.begin();
            for (int n = 0; n <= 10; n++) {
               float k = n / 10.0F;
               float sway = Mathf.sin(t * 0.16F - k * 4.0F + i * 1.9F) * 1.8F * k;
               AnomalyDraw.point(this.x + bx * (1.0F - 0.45F * k) + sway, this.y - 5.0F + 0.13F * bx * bx + len * k, wide * (0.3F + 2.6F * k * (1.0F - k)) * (1.0F - k * k) + 0.1F, alpha * (0.85F - 0.1F * layer) * (1.0F - k) * Mathf.clamp(k * 5.0F));
            }
            AnomalyDraw.end(layer == 0 ? deepRed : (layer == 1 ? orange : amber));
         }
      }
   }
}

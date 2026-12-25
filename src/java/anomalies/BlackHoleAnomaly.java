package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.Rand;
import arc.util.Time;
import java.util.ArrayList;
import java.util.Arrays;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.Damage;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;

public class BlackHoleAnomaly extends Anomaly {
   static final float grow = 10800.0F;
   static final float morph = 180.0F;
   static final float eatTime = 3600.0F;
   static final float holeLife = 18000.0F;
   static final float R0 = 9.0F;
   float s;
   int RT;
   int W;
   float RPX;
   /** client only: first clientUpdate() call after (re)creation */
   boolean clientInit;
   static final Color warm = Color.valueOf("ffd78a");
   static final Color soft = Color.valueOf("fff3d6");
   static final Color white = Color.valueOf("ffffff");
   static final Color black = Color.valueOf("000000");
   static final Color orange = Color.valueOf("ff8a1f");
   static final Color orangeDeep = Color.valueOf("e8590c");
   static final Color orangeHot = Color.valueOf("ffc27a");
   final float[] bx;
   final float[] by;
   final float[] bs;
   final Color[] bc;
   int bn;
   final ArrayList<Unit> doomed;
   final ArrayList<float[]> dd;
   int[] order;
   int eaten;
   boolean adj;
   boolean boom;
   float unitTimer;
   static final Effect blast = new Effect(100.0F, 700.0F, (var0) -> {
      Color var1 = Color.valueOf("2f7bff");
      Color var2 = Color.valueOf("8fd0ff");
      Color var3 = Color.valueOf("e8f6ff");
      float out = var0.fout(), grow = var0.finpow();
      AnomalyDraw.glow(var0.x, var0.y, 60.0F + grow * 110.0F, var1, out * 0.6F);
      AnomalyDraw.glow(var0.x, var0.y, out * 95.0F, var2, out * 0.8F);
      AnomalyDraw.glow(var0.x, var0.y, out * 50.0F, var3, out);
      AnomalyDraw.ray(var0.x, var0.y, 0.0F, out * 230.0F, out * 9.0F, var3, out);
      AnomalyDraw.ray(var0.x, var0.y, 90.0F, out * 130.0F, out * 6.0F, var3, out * 0.8F);
      AnomalyDraw.ring(var0.x, var0.y, grow * 150.0F, 1.0F + out * 14.0F, var1, out);
      AnomalyDraw.ring(var0.x, var0.y, grow * 150.0F, 0.6F + out * 4.0F, var3, out);
      AnomalyDraw.ring(var0.x, var0.y, grow * 95.0F, 0.6F + out * 6.0F, var2, out * 0.6F);
      Angles.randLenVectors((long)var0.id, 60, grow * 150.0F, (x, y) ->
         AnomalyDraw.glow(var0.x + x, var0.y + y, out * 11.0F + 0.6F, var2, out));
      Angles.randLenVectors((long)(var0.id + 7), 40, 20.0F + grow * 190.0F, (x, y) ->
         AnomalyDraw.streak(var0.x + x, var0.y + y, Mathf.angle(x, y), out * 26.0F + 3.0F, out * 2.4F + 0.3F, var3, out));
      Draw.reset();
   });

   public BlackHoleAnomaly() {
      this(1.0F);
   }

   public BlackHoleAnomaly(float var1) {
      this.bx = new float[256];
      this.by = new float[256];
      this.bs = new float[256];
      this.bc = new Color[256];
      this.doomed = new ArrayList();
      this.dd = new ArrayList();
      this.setScale(var1);
      this.tileRadius = 1;
   }

   /** Alpha scale. Also called on clients when the server re-sends the scale, so an alpha hole can never stay "normal". */
   void setScale(float var1) {
      if (this.s == var1 && this.RT != 0) {
         return;
      }

      this.s = var1;
      this.RT = Math.round(10.0F * var1);
      this.W = this.RT * 2 + 1;
      this.RPX = (float)this.RT * 8.0F;
      this.order = null;
      this.eaten = 0;
      this.clientInit = false;
   }

   /**
    * Client side. AnomalyManager.update() is not run on clients, so the hole never grew and never showed the
    * blocks being sucked in. This repeats the server's eating schedule (same tile order, same timing) but only
    * records the visual particles; the world itself is changed by the server and reaches clients as normal tile updates.
    */
   public void clientUpdate() {
      float var1 = 10980.0F;
      if (this.age < var1) {
         return;
      }

      if (this.order == null) {
         this.buildOrder();
      }

      int var2 = Math.round(this.x / 8.0F);
      int var3 = Math.round(this.y / 8.0F);
      int var4 = (int)(Math.min(1.0F, (this.age - var1) / 3600.0F) * (float)this.order.length);
      if (!this.clientInit) {
         // joined in the middle of the meal: skip the backlog instead of spawning hundreds of particles at once
         this.clientInit = true;
         this.eaten = Math.max(this.eaten, var4 - 6);
      }

      while(this.eaten < var4) {
         int var5 = this.order[this.eaten++];
         this.visualConsume(var2 + var5 / this.W - this.RT, var3 + var5 % this.W - this.RT);
      }

      if (!this.boom && this.life - this.age <= 20.0F) {
         this.boom = true;

         try {
            blast.at(this.x, this.y);
            Effect.shake(8.0F, 30.0F, this.x, this.y);
         } catch (Throwable var6) {
         }
      }

   }

   void visualConsume(int var1, int var2) {
      Tile var3 = Vars.world.tile(var1, var2);
      if (var3 != null) {
         boolean var4 = AnomalySettings.destroyWorld();
         if (var4 || var3.build != null) {
            int var5 = this.bn++ & 255;
            this.bx[var5] = (float)var1 * 8.0F;
            this.by[var5] = (float)var2 * 8.0F;
            this.bs[var5] = this.age;

            try {
               this.bc[var5] = var3.block() != Blocks.air ? var3.block().mapColor : var3.floor().mapColor;
            } catch (Throwable var6) {
               this.bc[var5] = white;
            }
         }
      }
   }

   public Color color() {
      return white;
   }

   void buildOrder() {
      int var1 = 0;
      int[] var2 = new int[this.W * this.W];

      for(int var3 = -this.RT; var3 <= this.RT; ++var3) {
         for(int var4 = -this.RT; var4 <= this.RT; ++var4) {
            if (Math.sqrt((double)(var3 * var3 + var4 * var4)) <= (double)((float)this.RT + 0.2F)) {
               var2[var1++] = (var3 + this.RT) * this.W + var4 + this.RT;
            }
         }
      }

      this.order = Arrays.copyOf(var2, var1);
      // seeded from the position so the server and every client eat the tiles in exactly the same order
      Rand var8 = new Rand((long)Float.floatToIntBits(this.x) * 31L + (long)Float.floatToIntBits(this.y) + (long)this.RT * 7919L);

      for(int var6 = var1 - 1; var6 > 0; --var6) {
         int var7 = var8.random(var6);
         int var5 = this.order[var6];
         this.order[var6] = this.order[var7];
         this.order[var7] = var5;
      }

   }

   public void update() {
      if (!this.adj) {
         this.adj = true;
         this.life = 28980.0F;
      }

      float var1 = 10980.0F;
      if (!(this.age < var1)) {
         if (this.order == null) {
            this.buildOrder();
         }

         int var2 = Math.round(this.x / 8.0F);
         int var3 = Math.round(this.y / 8.0F);
         int var4 = (int)(Math.min(1.0F, (this.age - var1) / 3600.0F) * (float)this.order.length);

         while(this.eaten < var4) {
            int var5 = this.order[this.eaten++];
            this.consume(var2 + var5 / this.W - this.RT, var3 + var5 % this.W - this.RT);
         }

         for(int var15 = this.doomed.size() - 1; var15 >= 0; --var15) {
            Unit var6 = (Unit)this.doomed.get(var15);
            float[] var7 = (float[])this.dd.get(var15);
            float var8 = (this.age - var7[2]) / 90.0F;
            if (var6.isValid() && !(var8 >= 1.0F)) {
               float var9 = var7[1] * (1.0F - var8 * var8);
               float var10 = var7[0] + var8 * var8 * 14.0F;
               var6.x = this.x + (float)Math.cos((double)var10) * var9;
               var6.y = this.y + (float)Math.sin((double)var10) * var9;
               var6.rotation += 25.0F;

               try {
                  var6.vel.set(0.0F, 0.0F);
               } catch (Throwable var13) {
               }
            } else {
               try {
                  if (var6.isValid()) {
                     var6.kill();
                  }
               } catch (Throwable var14) {
               }

               this.doomed.remove(var15);
               this.dd.remove(var15);
            }
         }

         this.unitTimer += Time.delta;
         if (this.unitTimer >= 25.0F) {
            this.unitTimer = 0.0F;
            ArrayList var16 = new ArrayList();
            Units.nearby(this.x - this.RPX, this.y - this.RPX, this.RPX * 2.0F, this.RPX * 2.0F, (var2x) -> {
               if (var2x.isValid() && !this.doomed.contains(var2x) && Mathf.dst(var2x.x, var2x.y, this.x, this.y) <= this.RPX) {
                  var16.add(var2x);
               }

            });
            if (!var16.isEmpty()) {
               Unit var17 = (Unit)var16.get(Mathf.random(var16.size() - 1));
               this.doomed.add(var17);
               this.dd.add(new float[]{(float)Math.atan2((double)(var17.y - this.y), (double)(var17.x - this.x)), Mathf.dst(var17.x, var17.y, this.x, this.y), this.age});
            }
         }

         if (!this.boom && this.life - this.age <= 20.0F) {
            this.boom = true;

            try {
               blast.at(this.x, this.y);
               Effect.shake(8.0F, 30.0F, this.x, this.y);
               Damage.damage(this.x, this.y, 152.0F * this.s, 5000.0F);
            } catch (Throwable var12) {
            }
         }

      }
   }

   void consume(int var1, int var2) {
      Tile var3 = Vars.world.tile(var1, var2);
      if (var3 != null) {
         boolean var4 = AnomalySettings.destroyWorld();
         if (var4 || var3.build != null) {
            int var5 = this.bn++ & 255;
            this.bx[var5] = (float)var1 * 8.0F;
            this.by[var5] = (float)var2 * 8.0F;
            this.bs[var5] = this.age;

            try {
               this.bc[var5] = var3.block() != Blocks.air ? var3.block().mapColor : var3.floor().mapColor;
            } catch (Throwable var11) {
               this.bc[var5] = white;
            }

            try {
               if (var3.block() != Blocks.air && (var4 || var3.build != null)) {
                  var3.setNet(Blocks.air);
               }
            } catch (Throwable var12) {
               try {
                  var3.setBlock(Blocks.air);
               } catch (Throwable var10) {
               }
            }

            if (var4) {
               try {
                  var3.setFloorNet(Blocks.space);
               } catch (Throwable var9) {
                  try {
                     var3.setFloor((Floor)Blocks.space);
                  } catch (Throwable var8) {
                  }
               }

            }
         }
      }
   }

   static float hash(int var0) {
      double var1 = Math.sin((double)var0 * 12.9898) * 43758.5453;
      return (float)(var1 - Math.floor(var1));
   }

   void disc(float var1, float var2, float var3, float var4, float var5) {
      float[] var6 = new float[]{3.2F, 1.8F, 0.8F};
      float[] var7 = new float[]{0.18F, 0.5F, 1.0F};

      for(int var8 = 0; var8 < 3; ++var8) {
         Lines.stroke(var6[var8] * var5);
         Draw.color(var8 == 2 ? white : (var8 == 1 ? soft : warm), var7[var8] * var4);
         byte var9 = 24;
         float var10 = 0.0F;
         float var11 = 0.0F;

         for(int var12 = 0; var12 <= var9; ++var12) {
            float var13 = var2 + (var3 - var2) * (float)var12 / (float)var9;
            float var14 = this.x + (float)Math.cos((double)var13) * var1 * 2.4F;
            float var15 = this.y + (float)Math.sin((double)var13) * var1 * 0.3F;
            if (var12 > 0) {
               Lines.line(var10, var11, var14, var15);
            }

            var10 = var14;
            var11 = var15;
         }
      }

   }

   public void draw() {
      float f = this.fade();
      float t = Time.time;
      // 0..1: how far the star has turned into a hole; how restless the star is before that
      float hole = this.age >= 10800.0F ? Math.min(1.0F, (this.age - 10800.0F) / 180.0F) : 0.0F;
      float unrest = Math.max(0.0F, Math.min(1.0F, (this.age - 9000.0F) / 1800.0F));
      boolean fx = AnomalyShaders.usable();
      float grow = this.order == null ? 1.0F : 1.0F + 1.2F * (float)this.eaten / (float)this.order.length;
      float lensR = Math.max(14.0F + 8.0F * unrest, 3.4F * 9.0F * this.s * hole * grow);
      // twist the surroundings; the black dot, the glow and the "eaten block" particles are drawn on top of it
      AnomalyShaders.distort(this.x, this.y, lensR, f * (0.35F + 0.65F * hole), AnomalyShaders.BLACKHOLE, 89.0F);
      Draw.z(89.0F);
      Draw.blend(Blending.additive);
      if (hole < 1.0F) {
         // a small white star with a cross of light
         float left = 1.0F - hole;
         float beat = 1.0F + 0.12F * (1.0F + unrest * 2.0F) * Mathf.sin(t * (0.12F + unrest * 0.3F));
         float r = (3.0F + 1.5F * unrest) * beat * (0.4F + 0.6F * left);
         AnomalyDraw.glow(this.x, this.y, r * 6.5F, soft, 0.35F * f * left);
         AnomalyDraw.glow(this.x, this.y, r * 3.0F, white, 0.6F * f * left);
         for (int i = 0; i < 4; i++) {
            boolean big = i % 2 == 0;
            AnomalyDraw.ray(this.x, this.y, i * 45.0F + t * 0.15F, r * (big ? 6.0F : 3.4F), r * (big ? 0.42F : 0.3F), i == 0 || i == 2 ? white : warm, (big ? 0.8F : 0.5F) * f * left);
         }
         AnomalyDraw.ring(this.x, this.y, r * 3.3F, 0.9F, warm, 0.3F * f * left);
         AnomalyDraw.glow(this.x, this.y, r * 1.7F, white, f * left);
         AnomalyDraw.glow(this.x, this.y, r * 1.2F, white, f * left);
         if (unrest > 0.3F) {
            for (int i = 0; i < 6; i++) {
               int seed = (int)(t / 4.0F) * 17 + i * 53;
               float a = hash(seed) * 360.0F, len = r * (2.2F + hash(seed + 1) * 3.0F) * unrest;
               AnomalyDraw.streak(this.x + Mathf.cosDeg(a) * len, this.y + Mathf.sinDeg(a) * len, a, len, 0.9F, white, 0.8F * f * left);
            }
         }
      }

      if (hole > 0.0F) {
         float r = 9.0F * this.s * hole * grow;
         Color c1 = fx ? orangeDeep : warm, c2 = fx ? orange : soft, c3 = fx ? orangeHot : white;
         AnomalyDraw.glow(this.x, this.y, r * 4.2F, c1, 0.4F * f * hole);
         AnomalyDraw.glow(this.x, this.y, r * 2.3F, c2, 0.4F * f * hole);

         // hot gas winding into the hole
         for (int i = 0; i < 7; i++) {
            float from = i * 51.4F + t * (1.5F + 0.15F * (i % 3));
            float far = r * (2.3F + 0.35F * (i % 3));
            AnomalyDraw.arc(this.x, this.y, far, r * 1.02F, from, 260.0F, r * 0.3F, i % 2 == 0 ? c1 : c2, (fx ? 0.55F : 0.3F) * f * hole);
            AnomalyDraw.arc(this.x, this.y, far * 0.92F, r * 1.02F, from + 15.0F, 230.0F, r * 0.08F, c3, (fx ? 0.7F : 0.4F) * f * hole);
         }

         if (!fx) {
            this.disc(r, 0.0F, (float)Math.PI, f, hole);
         }

         Draw.blend();
         Draw.color(black, f);
         Fill.circle(this.x, this.y, r);

         for (int i = 0; i < 256; ++i) {
            if (this.bc[i] != null && !(this.age - this.bs[i] >= 45.0F) && !(this.age < this.bs[i])) {
               float k = (this.age - this.bs[i]) / 45.0F;
               float dx = this.bx[i] - this.x;
               float dy = this.by[i] - this.y;
               float far = (float)Math.sqrt((double)(dx * dx + dy * dy));
               float a0 = (float)Math.atan2((double)dy, (double)dx);
               // the piece drags a trail along the way it came
               AnomalyDraw.begin();
               for (int n = 0; n <= 5; n++) {
                  float b = Math.max(k - n * 0.035F, 0.0F);
                  float d = far * (1.0F - b * b), a = a0 + b * 3.0F;
                  AnomalyDraw.point(this.x + (float)Math.cos((double)a) * d, this.y + (float)Math.sin((double)a) * d, 3.0F * (1.0F - 0.85F * k) * (1.0F - n / 6.0F), 0.6F * f * k * (1.0F - n / 5.0F));
               }
               AnomalyDraw.end(this.bc[i]);
               float d = far * (1.0F - k * k), a = a0 + k * 3.0F;
               Draw.color(this.bc[i], f * (1.0F - 0.3F * k));
               Fill.square(this.x + (float)Math.cos((double)a) * d, this.y + (float)Math.sin((double)a) * d, 4.2F * (1.0F - 0.85F * k), a * 57.2958F + k * 360.0F);
            }
         }

         // the ring of light at the very edge, one side of it brighter
         Draw.blend(Blending.additive);
         AnomalyDraw.ring(this.x, this.y, r * 1.08F, r * 0.45F, c1, 0.5F * f * hole);
         AnomalyDraw.ring(this.x, this.y, r * 1.05F, 0.8F + r * 0.1F, c2, 0.9F * f * hole);
         AnomalyDraw.ring(this.x, this.y, r * 1.04F, 0.5F + r * 0.03F, c3, f * hole);
         AnomalyDraw.arc(this.x, this.y, r * 1.06F, r * 1.06F, 90.0F + t * 0.4F, 220.0F, 0.9F + r * 0.14F, c3, f * hole);

         if (!fx) {
            this.disc(r, (float)Math.PI, 2.0F * (float)Math.PI, f, hole);
         }

         // sparks falling in
         for (int i = 0; i < 22; i++) {
            float k = (t * (0.004F + hash(i * 7) * 0.006F) + hash(i)) % 1.0F;
            float a = hash(i + 100) * 360.0F + k * 286.0F;
            float d = r * (1.15F + 3.6F * (1.0F - k));
            AnomalyDraw.streak(this.x + Mathf.cosDeg(a) * d, this.y + Mathf.sinDeg(a) * d, a + 90.0F + 45.0F * (1.0F - k * 0.6F), 3.0F + 5.0F * k, 0.9F, i % 3 == 0 ? c3 : c2, 0.95F * f * hole * Mathf.clamp(k * 3.0F));
         }
      }

      Draw.blend();
      Drawf.light(this.x, this.y, (40.0F + 30.0F * hole) * this.s, fx && hole > 0.0F ? orange : white, 0.5F * f);
      Draw.reset();
   }
}

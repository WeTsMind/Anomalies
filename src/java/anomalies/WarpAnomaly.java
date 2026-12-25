package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.world.Block;
import mindustry.world.Tile;

public class WarpAnomaly extends Anomaly {
   static final Color violet = Color.valueOf("a35cff");
   static final Color light = Color.valueOf("e2c8ff");
   static final Color cyan = Color.valueOf("5ff0ff");
   static final Color abyss = Color.valueOf("05000d");
   static final Color deep = Color.valueOf("1b0838");
   final float s;
   final float HALF;
   final float blockRange;
   static final Map<Unit, Float> lastTp = new WeakHashMap();
   static final Effect fx = new Effect(45.0F, 200.0F, (e) -> {
      float out = e.fout(), grow = e.finpow();
      AnomalyDraw.glow(e.x, e.y, 10.0F + grow * 20.0F, violet, out * 0.6F);
      AnomalyDraw.glow(e.x, e.y, 14.0F * out, light, out);
      AnomalyDraw.ring(e.x, e.y, grow * 22.0F, 0.5F + out * 3.0F, cyan, out);
      for (int i = 0; i < 4; i++) {
         AnomalyDraw.arc(e.x, e.y, 4.0F + grow * 22.0F, 2.0F, i * 90.0F + grow * 260.0F, 170.0F, 0.4F + out * 1.8F, i % 2 == 0 ? violet : cyan, out);
      }
      Angles.randLenVectors((long)e.id, 16, grow * 28.0F, (x, y) ->
         AnomalyDraw.streak(e.x + x, e.y + y, Mathf.angle(x, y), 2.0F + out * 6.0F, 0.3F + out * 1.2F, light, out));
   });
   float timer;
   float blockTimer;
   float flash;

   public WarpAnomaly() {
      this(1.0F);
   }

   public WarpAnomaly(float var1) {
      this.s = var1;
      this.HALF = 12.0F * var1;
      this.blockRange = 4.5F * var1;
      this.tileRadius = Math.max(1, Math.round(1.5F * var1));
   }

   public Color color() {
      return violet;
   }

   static boolean freeSpot(int var0, int var1, int var2) {
      for(int var3 = -var2; var3 <= var2; ++var3) {
         for(int var4 = -var2; var4 <= var2; ++var4) {
            Tile var5 = Vars.world.tile(var0 + var3, var1 + var4);
            if (var5 == null || var5.block() != Blocks.air || var5.solid()) {
               return false;
            }

            try {
               if (var5.floor().isDeep()) {
                  return false;
               }
            } catch (Throwable var7) {
            }
         }
      }

      return true;
   }

   int[] find(int var1) {
      int var2 = Vars.world.width();
      int var3 = Vars.world.height();
      if (var2 > 2 * var1 + 3 && var3 > 2 * var1 + 3) {
         for(int var4 = 0; var4 < 150; ++var4) {
            int var5 = Mathf.random(var1 + 1, var2 - var1 - 2);
            int var6 = Mathf.random(var1 + 1, var3 - var1 - 2);
            if (!(Mathf.dst((float)var5 * 8.0F, (float)var6 * 8.0F, this.x, this.y) < 64.0F) && freeSpot(var5, var6, var1)) {
               return new int[]{var5, var6};
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public void update() {
      if (this.flash > 0.0F) {
         this.flash -= Time.delta;
      }

      float var1 = this.fade();
      if (!(var1 < 0.9F)) {
         this.timer += Time.delta;
         if (this.timer >= 3.0F) {
            this.timer = 0.0F;
            ArrayList<Unit> var2 = new ArrayList<>();
            Units.nearby(this.x - this.HALF, this.y - this.HALF, this.HALF * 2.0F, this.HALF * 2.0F, (var2x) -> {
               if (var2x.isValid() && !var2x.isFlying()) {
                  if (!(Math.abs(var2x.x - this.x) > this.HALF) && !(Math.abs(var2x.y - this.y) > this.HALF)) {
                     Float var3 = (Float)lastTp.get(var2x);
                     if (var3 == null || !(Time.time - var3 < 60.0F)) {
                        var2.add(var2x);
                     }
                  }
               }
            });

            for(Unit var4 : var2) {
               int[] var5 = this.find(1);
               if (var5 == null) {
                  break;
               }

               fx.at(var4.x, var4.y);
               var4.x = (float)var5[0] * 8.0F;
               var4.y = (float)var5[1] * 8.0F;

               try {
                  var4.vel.set(0.0F, 0.0F);
               } catch (Throwable var7) {
               }

               lastTp.put(var4, Time.time);
               fx.at(var4.x, var4.y);
               this.flash = 20.0F;
            }
         }

         this.blockTimer += Time.delta;
         if (this.blockTimer >= 45.0F) {
            this.blockTimer = 0.0F;
            this.moveBlock();
         }

      }
   }

   void moveBlock() {
      int var1 = Math.round(this.x / 8.0F);
      int var2 = Math.round(this.y / 8.0F);
      ArrayList var3 = new ArrayList();
      int var4 = (int)Math.ceil((double)this.blockRange) + 1;

      for(int var5 = -var4; var5 <= var4; ++var5) {
         for(int var6 = -var4; var6 <= var4; ++var6) {
            if (!(Math.sqrt((double)(var5 * var5 + var6 * var6)) > (double)this.blockRange)) {
               Tile var7 = Vars.world.tile(var1 + var5, var2 + var6);
               if (var7 != null && var7.build != null) {
                  Building var8 = var7.build;
                  if (!var3.contains(var8) && !var8.block.name.contains("core")) {
                     var3.add(var8);
                  }
               }
            }
         }
      }

      if (!var3.isEmpty()) {
         Building var17 = (Building)var3.get(Mathf.random(var3.size() - 1));
         Block var18 = var17.block;
         int var19 = Math.max(1, (var18.size + 1) / 2);
         int[] var20 = this.find(var19);
         if (var20 != null) {
            Tile var9 = Vars.world.tile(var20[0], var20[1]);
            Tile var10 = var17.tile;
            Object var11 = null;

            try {
               var11 = var17.config();
            } catch (Throwable var16) {
            }

            float var12 = var17.x;
            float var13 = var17.y;
            var9.setNet(var18, var17.team, var17.rotation);
            var10.setNet(Blocks.air);

            try {
               if (var11 != null && var9.build != null) {
                  var9.build.configureAny(var11);
               }
            } catch (Throwable var15) {
            }

            fx.at(var12, var13);
            fx.at((float)var20[0] * 8.0F, (float)var20[1] * 8.0F);
            this.flash = 20.0F;
         }
      }
   }

   static float hash(int var0) {
      double var1 = Math.sin((double)var0 * 12.9898) * 43758.5453;
      return (float)(var1 - Math.floor(var1));
   }

   public void draw() {
      AnomalyShaders.distort(this.x, this.y, 30.0F * this.s, this.fade(), AnomalyShaders.WARP, 88.0F);
      boolean fx = AnomalyShaders.usable();
      float f = this.fade();
      float t = Time.time;
      float r = 11.5F * this.s;
      float jump = Mathf.clamp(this.flash / 20.0F); // something has just been moved
      float beat = 0.85F + 0.15F * Mathf.sin(t * 0.1F) + 0.4F * jump;
      float z = 88.0F;
      Draw.z(z);
      if (!fx) {
         Draw.blend(Blending.additive);
         AnomalyDraw.glow(this.x, this.y, r * 2.6F, violet, 0.55F * f * beat);
         Draw.blend();
         Draw.z(z + 0.1F);
         Draw.color(abyss, f);
         Fill.circle(this.x, this.y, r);
         Draw.z(z + 0.2F);
         AnomalyDraw.glow(this.x, this.y, r, deep, f);
         Draw.z(z + 0.4F);
         Draw.blend(Blending.additive);
         for (int i = 0; i < 5; i++) {
            AnomalyDraw.arc(this.x, this.y, r * 0.95F, r * 0.1F, i * 72.0F - t * 1.7F, 210.0F, 1.7F * this.s, i % 2 == 0 ? violet : cyan, 0.55F * f);
         }
         // stars of the other side
         for (int i = 0; i < 12; i++) {
            float a = hash(i * 13) * 360.0F, d = r * 0.85F * (float)Math.sqrt(hash(i * 7 + 3));
            AnomalyDraw.glow(this.x + Mathf.cosDeg(a) * d, this.y + Mathf.sinDeg(a) * d, 0.9F, Color.white, f * (0.3F + 0.7F * Mathf.absin(t + i * 31.0F, 9.0F, 1.0F)));
         }
      }

      // the rim: a violet haze, a thin cyan line and two bright runners; the bubble itself is drawn by the shader when it is on
      Draw.z(z + 0.5F);
      Draw.blend(Blending.additive);
      AnomalyDraw.ring(this.x, this.y, r, 4.0F * this.s, violet, 0.55F * f * beat);
      AnomalyDraw.ring(this.x, this.y, r, 1.2F, cyan, 0.8F * f * beat);
      for (int i = 0; i < 2; i++) {
         AnomalyDraw.arc(this.x, this.y, r, r, i * 180.0F + t * 2.0F, 120.0F, 1.7F, light, 0.95F * f);
      }
      if (jump > 0.0F) {
         AnomalyDraw.glow(this.x, this.y, r * 2.0F, light, 0.6F * jump * f);
         AnomalyDraw.ring(this.x, this.y, r * (1.0F + 1.4F * (1.0F - jump)), 2.0F, cyan, jump * f);
      }

      // loops of light around the bubble, turned different ways
      for (int i = 0; i < 6; i++) {
         float dir = i % 2 == 0 ? 1.0F : -1.0F;
         float d = r * (1.3F + 0.1F * i);
         AnomalyDraw.orbit(this.x, this.y, d, d, 0.55F + 0.08F * i, i * 60.0F + t * 0.2F * dir, i * 97.0F + t * dir * (1.5F + 0.2F * i), 150.0F, 1.0F * this.s, i % 3 == 0 ? cyan : (i % 3 == 1 ? violet : light), 0.65F * f);
      }

      Draw.z(z + 0.6F);
      for (int i = 0; i < 26; i++) {
         float d = r * (1.15F + hash(i * 3) * 0.8F);
         float speed = (0.012F + hash(i * 5) * 0.03F) * (i % 2 == 0 ? 1.0F : -1.0F);
         float a = hash(i) * 360.0F + t * speed * 57.2958F;
         float px = this.x + Mathf.cosDeg(a) * d, py = this.y + Mathf.sinDeg(a) * d;
         float al = (0.5F + 0.5F * hash(i + 40)) * f;
         Color c = i % 3 == 0 ? cyan : (i % 3 == 1 ? violet : light);
         if (i % 3 == 0) {
            AnomalyDraw.glow(px, py, 1.6F + hash(i + 9) * 1.8F, c, al);
         } else if (i % 3 == 1) {
            AnomalyDraw.glow(px, py, 3.2F, c, al * 0.5F);
            Draw.color(c, al);
            Fill.square(px, py, 0.7F + hash(i + 9) * 0.8F, a + t * 4.0F);
         } else {
            AnomalyDraw.streak(px, py, a + (speed > 0.0F ? 90.0F : -90.0F), 6.5F, 0.8F, c, al);
         }
      }

      Draw.blend();
      Drawf.light(this.x, this.y, 36.0F * this.s, violet, 0.5F * f * beat);
      Draw.reset();
   }
}

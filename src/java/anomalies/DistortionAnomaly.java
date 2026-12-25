package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import java.util.Objects;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;

public class DistortionAnomaly extends Anomaly {
   static final float R = 16.0F;
   static final Color violet = Color.valueOf("a65cff");
   static final Color pale = Color.valueOf("e7d4ff");

   public DistortionAnomaly() {
      this.tileRadius = 2;
   }

   public Color color() {
      return violet;
   }

   /**
    * A remote player's unit is client-authoritative: whatever the server does to its velocity is overwritten by the
    * client's next snapshot and only arrives back as a delayed push, so the player could walk into the field and
    * then get thrown out a moment later. So the owning client pushes its own unit (no delay) and the server skips it.
    */
   boolean ownedByRemotePlayer(Unit var1) {
      try {
         return Vars.net.server() && var1.isPlayer() && var1.getPlayer() != null && !var1.getPlayer().isLocal();
      } catch (Throwable var2) {
         return false;
      }
   }

   void push(Unit var2) {
      float var3 = 16.0F + var2.hitSize / 2.0F;
      float var4 = var2.dst(this.x, this.y);
      if (!(var4 > var3) && var2.isValid()) {
         float var5 = 0.9F + (1.0F - var4 / var3) * 1.6F;
         Tmp.v1.set(var2.x - this.x, var2.y - this.y);
         if (Tmp.v1.isZero()) {
            Tmp.v1.set(1.0F, 0.0F).rotate(Mathf.random(360.0F));
         }

         Tmp.v1.nor().scl(var5 * Time.delta);
         var2.vel.add(Tmp.v1);
      }
   }

   /** Client: push only the local player's own unit, every frame, exactly like the server would. */
   public void clientUpdate() {
      Unit var1 = Vars.player == null ? null : Vars.player.unit();
      if (var1 != null && var1.isValid()) {
         this.push(var1);
      }
   }

   public void update() {
      AnomalyManager.tmp.clear();
      float var10000 = this.x - 16.0F - 16.0F;
      float var10001 = this.y - 16.0F - 16.0F;
      Seq var10004 = AnomalyManager.tmp;
      Objects.requireNonNull(var10004);
      Units.nearby(var10000, var10001, 64.0F, 64.0F, var10004::add);

      for(Unit var2 : AnomalyManager.tmp) {
         if (!this.ownedByRemotePlayer(var2)) {
            this.push(var2);
         }
      }

   }

   public void draw() {
      float var1 = this.fade();
      float var2 = Time.time;
      boolean fx = AnomalyShaders.usable();
      if (fx) {
         // real space distortion behind the anomaly; its own drawing stays on top
         AnomalyShaders.distort(this.x, this.y, 18.0F, var1, AnomalyShaders.BARRIER, 88.0F);
         // barrier look: no border at all, the zone is only the distortion itself
         Draw.reset();
         return;
      }

      Draw.blend(Blending.additive);
      AnomalyDraw.glow(this.x, this.y, 24.0F, violet, 0.5F * var1);

      // waves drawn into the middle
      for (int i = 0; i < 4; i++) {
         float k = (var2 / 90.0F + i / 4.0F) % 1.0F;
         AnomalyDraw.ring(this.x, this.y, 16.0F * (1.0F - k) + 1.0F, 1.6F, violet, 0.7F * var1 * k);
      }

      for (int i = 0; i < 4; i++) {
         AnomalyDraw.arc(this.x, this.y, 1.0F, 16.0F, i * 90.0F + var2 * 1.6F, 190.0F, 2.2F, i % 2 == 0 ? pale : violet, 0.75F * var1);
      }

      // the wavering edge
      for (int layer = 0; layer < 2; layer++) {
         AnomalyDraw.begin();
         for (int i = 0; i <= 38; i++) {
            float a = i / 38.0F * 360.0F;
            float r = 16.0F + Mathf.sinDeg(a * 6.0F + var2 * 2.0F) * 1.3F + Mathf.sinDeg(a * 3.0F - var2 * 1.3F) * 1.1F;
            AnomalyDraw.point(this.x + Mathf.cosDeg(a) * r, this.y + Mathf.sinDeg(a) * r, layer == 0 ? 3.6F : 1.1F, var1 * (layer == 0 ? 0.45F : 0.95F));
         }
         AnomalyDraw.end(layer == 0 ? violet : pale);
      }

      AnomalyDraw.glow(this.x, this.y, 4.0F, pale, 0.8F * var1);
      Draw.blend();
      Drawf.light(this.x, this.y, 48.0F, violet, 0.45F * var1);
      Draw.reset();
   }
}

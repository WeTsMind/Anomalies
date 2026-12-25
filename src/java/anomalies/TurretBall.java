package anomalies;

import arc.math.Mathf;
import arc.util.Time;
import java.util.ArrayList;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Entityc;
import mindustry.gen.Unit;

public class TurretBall extends BallLightningAnomaly {
   static final float SPEED = 2.2F;
   static final float LIFE = 150.0F;
   static final float STRIKE_DAMAGE = 150.0F;
   static final float STRIKE_INTERVAL = 15.0F;
   static final float UNIT_RADIUS = 24.0F;
   static final int BUILD_RADIUS = 2;
   static final int MAX_TARGETS = 3;
   public Team team;
   /** damage of one strike (a strike every 15 ticks, up to 3 targets); the Anomaly Turret's own balls hit for less */
   public float strikeDamage = STRIKE_DAMAGE;
   float vx;
   float vy;
   float ox;
   float oy;
   float orad;

   public TurretBall() {
      this(1.0F);
   }

   public TurretBall(float var1) {
      super(var1);
      this.cd = 0.0F;
   }

   public void launch(float var1, Team var2) {
      this.team = var2;
      this.rotation = var1;
      this.vx = Mathf.cosDeg(var1) * 2.2F;
      this.vy = Mathf.sinDeg(var1) * 2.2F;
   }

   public float fade() {
      return Mathf.clamp(Math.min(this.age, this.life - this.age) / 8.0F);
   }

   public void update() {
      for(int var4 = 0; var4 < 9; ++var4) {
         if (this.st[var4] > 0.0F) {
            this.st[var4] -= Time.delta;
         }
      }

      this.act = Math.max(0.0F, this.act - Time.delta / 60.0F);
      this.x += this.vx * Time.delta;
      this.y += this.vy * Time.delta;
      if (this.orad > 0.0F && Mathf.dst(this.x, this.y, this.ox, this.oy) > this.orad) {
         this.dead = true;
      } else {
         float var14 = 160.0F;
         if (!(this.x < -var14) && !(this.y < -var14) && !(this.x > (float)Vars.world.width() * 8.0F + var14) && !(this.y > (float)Vars.world.height() * 8.0F + var14)) {
            this.cd -= Time.delta;
            if (!(this.cd > 0.0F)) {
               Team var5 = this.team;
               ArrayList var6 = new ArrayList();
               Units.nearby(this.x - 24.0F, this.y - 24.0F, 48.0F, 48.0F, (var2x) -> {
                  if (var2x.isValid() && var2x.team != var5) {
                     var6.add(var2x);
                  }

               });
               int var7 = Math.round(this.x / 8.0F);
               int var8 = Math.round(this.y / 8.0F);

               for(int var3 = -2; var3 <= 2; ++var3) {
                  for(int var2 = -2; var2 <= 2; ++var2) {
                     Building var9 = Vars.world.build(var7 + var3, var8 + var2);
                     if (var9 != null && var9.team != var5 && var9.team != Team.derelict && !var6.contains(var9)) {
                        var6.add(var9);
                     }
                  }
               }

               if (var6.isEmpty()) {
                  this.cd = 3.0F;
               } else {
                  this.cd = 15.0F;
                  this.act = 1.0F;
                  int var13 = Math.min(var6.size(), 3);

                  for(int var12 = 0; var12 < var13; ++var12) {
                     Object var1 = var6.remove(Mathf.random(var6.size() - 1));
                     float var10;
                     float var15;
                     if (var1 instanceof Building) {
                        Building var11 = (Building)var1;
                        var10 = var11.x;
                        var15 = var11.y;
                        AlloyDmg.hit(var11, this.strikeDamage);
                     } else {
                        Unit var16 = (Unit)var1;
                        var10 = var16.x;
                        var15 = var16.y;
                        AlloyDmg.hit(var16, this.strikeDamage);
                     }

                     this.sx[var12] = var10;
                     this.sy[var12] = var15;
                     this.st[var12] = 14.0F;
                     this.sd[var12] = this.salt += 977;
                  }

               }
            }
         } else {
            this.dead = true;
         }
      }
   }

   public void draw() {
      this.drawBall(this.x, this.y, this.fade());
   }

   public void removed() {
      super.removed();
      BallBurstFx.play(this.x, this.y);
   }

   void origin(Entityc var1, float var2, float var3) {
      this.ox = var2;
      this.oy = var3;
      this.orad = 120.0F;
      if (var1 instanceof Building) {
         Building var4 = (Building)var1;
         this.ox = var4.x;
         this.oy = var4.y;
         if (var4.block instanceof AnomalyTurret) {
            this.orad = ((AnomalyTurret)var4.block).range;
         }
      }

   }
}

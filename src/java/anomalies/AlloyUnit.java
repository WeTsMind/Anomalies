package anomalies;

import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.entities.Leg;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Bullet;
import mindustry.gen.LegsUnit;
import mindustry.gen.Legsc;
import mindustry.gen.Unit;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.blocks.defense.turrets.Turret;

public class AlloyUnit extends UnitType {
   static final Color glow = Color.valueOf("ffd21f");
   static final Color body = Color.valueOf("ffe95e");
   static final Color core = Color.valueOf("fff8d0");
   static final float CY = 3.0F;
   static final float RELOAD = 180.0F;
   static final float SPEED = 1.0666667F;
   static final float RANGE = 80.0F;

   public AlloyUnit(String var1) {
      super(var1);
      this.constructor = LegsUnit::create;
      this.alwaysUnlocked = true;
      this.health = 550.0F;
      this.armor = 4.0F;
      this.speed = 0.5F;
      this.hitSize = 18.0F;
      this.rotateSpeed = 4.0F;
      this.drag = 0.11F;
      this.accel = 0.2F;
      this.hovering = true;
      this.allowLegStep = true;
      // climbs over walls, so it is drawn above bridges and power beams (like the vanilla leg units)
      this.groundLayer = mindustry.graphics.Layer.legUnit;
      this.lockLegBase = true;
      this.legCount = 6;
      this.legGroupSize = 3;
      // sprites from alloy.ase, drawn 1:1: alloy-leg.png (39 px) runs from the hull to the joint = legLength / 2;
      // alloy-leg-base.png (outer part + foot, 54 px) starts 15 px before the joint and lies under the inner part
      this.legLength = 19.5F;
      this.legExtension = 3.75F;
      this.legBaseUnder = true;
      this.legBaseOffset = 5.0F;
      this.legMoveSpace = 1.0F;
      this.legForwardScl = 0.7F;
      this.legContinuousMove = true;
      this.legStraightness = 0.25F;
      this.legMaxLength = 1.1F;
      this.legMinLength = 0.2F;
      this.legLengthScl = 0.96F;
      this.outlines = false;
      this.drawCell = true; // alloy-cell.png: the white pieces at the base of the horns, team colour
      this.targetAir = true;
      this.range = 80.0F;
      this.maxRange = 80.0F;
      Weapon var2 = new Weapon("anomalies-alloy-launcher");
      var2.x = 0.0F;
      var2.y = 3.0F;
      var2.mirror = false;
      var2.rotate = false;
      var2.shootCone = 8.0F;
      var2.reload = 180.0F;
      var2.recoil = 0.0F;
      var2.shootY = 0.0F;
      var2.bullet = new AlloyShot();

      try {
         if (Blocks.foreshadow instanceof Turret) {
            var2.shootSound = ((Turret)Blocks.foreshadow).shootSound;
         }
      } catch (Throwable var4) {
      }

      this.weapons.add(var2);
   }

   @Override
   public Color cellColor(Unit unit) {
      return TeamTint.cell(unit);
   }

   public void draw(Unit var1) {
      float var2 = 0.0F;
      if (var1.mounts.length > 0) {
         float var3 = 180.0F - var1.mounts[0].reload;
         if (var3 < 1.5F) {
            var2 = 4.5F * var3 / 1.5F;
         } else {
            float var4 = Math.max(0.0F, 1.0F - (var3 - 1.5F) / 50.0F);
            var2 = 4.5F * var4 * var4 * (3.0F - 2.0F * var4);
         }
      }

      if (var2 <= 0.01F) {
         this.drawAll(var1);
      } else {
         float var18 = -Mathf.cosDeg(var1.rotation) * var2;
         float var19 = -Mathf.sinDeg(var1.rotation) * var2;
         Leg[] var5 = var1 instanceof Legsc ? ((Legsc)var1).legs() : null;
         var1.x += var18;
         var1.y += var19;
         if (var5 != null) {
            for(Leg var9 : var5) {
               var9.joint.add(var18 / 2.0F, var19 / 2.0F);
            }
         }

         boolean var16 = false;

         try {
            var16 = true;
            this.drawAll(var1);
            var16 = false;
         } finally {
            if (var16) {
               var1.x -= var18;
               var1.y -= var19;
               if (var5 != null) {
                  for(Leg var14 : var5) {
                     var14.joint.sub(var18 / 2.0F, var19 / 2.0F);
                  }
               }

            }
         }

         var1.x -= var18;
         var1.y -= var19;
         if (var5 != null) {
            for(Leg var23 : var5) {
               var23.joint.sub(var18 / 2.0F, var19 / 2.0F);
            }
         }

      }
   }

   void drawAll(Unit var1) {
      // the hull, then the charging ball over it; both on the body layer, so they never float over other units (see UnitZ)
      float z = UnitZ.of(this, var1);
      Draw.z(z);
      super.draw(var1);
      this.drawOrb(var1, z);
   }

   void drawOrb(Unit var1, float z) {
      float var2 = var1.rotation;
      float var13 = 1.0F;
      if (var1.mounts.length > 0) {
         var13 = Mathf.clamp(1.0F - var1.mounts[0].reload / 180.0F);
      }

      if (var13 > 0.02F) {
         float var14 = var1.x + Mathf.cosDeg(var2) * 3.0F;
         float var15 = var1.y + Mathf.sinDeg(var2) * 3.0F;
         float var16 = 0.35F * AlphaSettings.scale() * var13;
         float var17 = 0.9F + 0.1F * Mathf.sin(Time.time * 0.3F);
         Draw.z(z);
         Draw.blend(Blending.additive);
         Draw.color(body, 0.55F * var13);
         Fill.circle(var14, var15, 4.0F * var17 * var16);
         Draw.color(core, 0.9F * var13);
         Fill.circle(var14, var15, 2.2F * var17 * var16);
         Draw.blend();
      }

      Draw.reset();
   }

   static class AlloyShot extends BulletType {
      AlloyShot() {
         super(0.01F, 0.0F);
         this.lifetime = 1.0F;
         this.collides = false;
         this.collidesTiles = false;
         this.collidesAir = false;
         this.collidesGround = false;
         this.hittable = false;
         this.absorbable = false;
         this.keepVelocity = false;
         this.rangeOverride = 80.0F;
         this.shootEffect = Fx.none;
         this.smokeEffect = Fx.none;
         this.hitEffect = Fx.none;
         this.despawnEffect = Fx.none;
      }

      public void init(Bullet var1) {
         super.init(var1);
         AnomalyManager.reflected.add(var1.id);
      }

      public void draw(Bullet var1) {
      }

      public void despawned(Bullet var1) {
         super.despawned(var1);
         if (!Vars.net.client()) {
            float var2 = var1.rotation();
            AlloyBall var3 = new AlloyBall(AlphaSettings.scale());
            ((TurretBall)var3).launch(var2, var1.team);
            var3.vx = Mathf.cosDeg(var2) * 2.0F;
            var3.vy = Mathf.sinDeg(var2) * 2.0F;
            AnomalyManager.place(var3, var1.x, var1.y);
            var3.age = 0.0F;
            var3.life = 1500.0F;
            var3.ox = var1.x;
            var3.oy = var1.y;
            var3.orad = 160.0F;
         }
      }
   }
}

package anomalies;

import arc.graphics.Blending;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.turrets.PowerTurret;
import mindustry.world.meta.BuildVisibility;

/**
 * Armageddon ("армагедон"): a 3x3 power turret that fires the alpha ball lightning. The ball flies straight and strikes
 * everything around it on its way, 300 damage a second to each target. Every shot kicks the head back a little and
 * lightning flickers for a moment on the yellow bumps at the front of its two prongs, the same lightning the ball has.
 *
 * Sprites (armagedon.ase): name (the head, pointing up, centred on its pivot), name-base, name-icon.
 */
public class ArmageddonTurret extends PowerTurret {
   /** damage a second to each target the ball strikes */
   static final float DPS = 600.0F;
   /** how long the lightning on the bumps lasts after a shot, ticks */
   static final float FLASH = 14.0F;
   /** the yellow bumps of the prongs: distance forward from the pivot and to the right, world units (sprite px / 4) */
   static final float[] BUMP_F = {12.25F, 12.25F, 7.75F, 7.75F, 7.25F, 7.25F};
   static final float[] BUMP_R = {-5.5F, 5.5F, -2.5F, 2.5F, -5.75F, 5.75F};
   /** which way the lightning leaves each bump: degrees from the forward direction, to the right */
   static final float[] BUMP_OUT = {-80.0F, 80.0F, 60.0F, -60.0F, -95.0F, 95.0F};

   static final BallLightningAnomaly fx = new BallLightningAnomaly();

   public ArmageddonTurret(String name) {
      super(name);
      this.requirements(Category.turret, BuildVisibility.shown, ItemStack.with(new Object[]{
         AnomalyMod.goldNugget, 100, Items.silicon, 75, Items.graphite, 120, Items.tungsten, 50, AnomalyMod.aquatium, 100}));
      this.size = 3;
      this.health = 2200;
      // 300 power units a second
      this.consumePower(5.0F);
      // 0.3 shots a second
      this.reload = 200.0F;
      this.range = 200.0F;
      this.rotateSpeed = 3.0F;
      // a small kick back on every shot
      this.recoil = 2.5F;
      this.recoilTime = 24.0F;
      this.shake = 1.0F;
      // the ball is born in the middle of the head (the diamond around the pivot) and flies out from there
      this.shootY = 0.0F;
      this.shootCone = 10.0F;
      this.targetAir = true;
      this.targetGround = true;
      this.shootSound = GeraniumUnit.shootSound();
      this.shootType = new ArmageddonShot(this);
      this.buildType = ArmageddonBuild::new;
   }

   /** the invisible shot: it turns into the alpha ball lightning right where it was fired, in the middle of the head */
   static class ArmageddonShot extends StraightShot {
      final ArmageddonTurret turret;

      ArmageddonShot(ArmageddonTurret turret) {
         this.turret = turret;
      }

      @Override
      public void despawned(Bullet b) {
         // not super.despawned: that would release a normal ball
         if (!Vars.net.client()) {
            TurretBall ball = new TurretBall(AlphaSettings.scale());
            ball.launch(b.rotation(), b.team);
            ball.strikeDamage = DPS * TurretBall.STRIKE_INTERVAL / 60.0F;
            AnomalyManager.place(ball, b.originX, b.originY);
            ball.age = 0.0F;
            ball.origin(b.owner, b.x, b.y);
            // it flies a little past the turret's range, then bursts
            ball.orad = this.turret.range + 16.0F;
            ball.life = (ball.orad + 16.0F) / TurretBall.SPEED;
         }
      }
   }

   @Override
   public void load() {
      super.load();
      // the menu icon is a picture of its own: the head is bigger than the base
      this.fullIcon = this.uiIcon = arc.Core.atlas.find(this.name + "-icon");
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      TurretPatch.plan(this, plan, 0.0F);
   }

   public class ArmageddonBuild extends PowerTurretBuild {
      float lastHeat;
      float shotTime = -100000.0F;

      @Override
      public void draw() {
         // no shadow under the head (the same trick as the Anomaly Turret: the shadow colour goes transparent)
         TurretPatch.shadowOff();
         super.draw();
         TurretPatch.shadowOn();
         // a shot sets the heat to 1 (also on clients): that is when the bumps flash
         if (this.heat - this.lastHeat > 0.5F) this.shotTime = Time.time;
         this.lastHeat = this.heat;
         float rot = this.rotation;
         float cos = Mathf.cosDeg(rot), sin = Mathf.sinDeg(rot);
         float hx = this.x + this.recoilOffset.x, hy = this.y + this.recoilOffset.y;
         int frame = (int)(Time.time / 3.0F);
         Draw.z(50.1F);
         Draw.blend(Blending.additive);
         this.drawEmbryo(hx, hy, frame);
         float t = 1.0F - (Time.time - this.shotTime) / FLASH;
         if (t <= 0.0F) {
            Draw.blend();
            Draw.reset();
            return;
         }
         float fade = Mathf.clamp(t * 1.6F);
         for (int i = 0; i < BUMP_F.length; i++) {
            float f = BUMP_F[i], r = BUMP_R[i];
            float bx = hx + cos * f + sin * r, by = hy + sin * f - cos * r;
            for (int k = 0; k < 2; k++) {
               int seed = frame * 31 + i * 977 + k * 211 + this.id * 7;
               if (BallLightningAnomaly.hash(seed) < 0.2F) continue;
               float ang = rot - BUMP_OUT[i] + (BallLightningAnomaly.hash(seed + 1) - 0.5F) * 110.0F;
               float len = (5.0F + BallLightningAnomaly.hash(seed + 2) * 7.0F) * (0.6F + 0.4F * fade);
               fx.layered(bx, by, bx + Mathf.cosDeg(ang) * len, by + Mathf.sinDeg(ang) * len, seed + 5, 2.4F, fade);
            }
         }
         Draw.blend();
         Draw.reset();
      }

      /**
       * The ball lightning being born in the middle of the head: it grows while the turret reloads (only with power),
       * crackles with tiny arcs once it is big, and is gone the moment it is fired.
       */
      void drawEmbryo(float hx, float hy, int frame) {
         float powered = this.power == null ? 1.0F : Mathf.clamp(this.power.status);
         float ch = Mathf.clamp(this.reloadCounter / ArmageddonTurret.this.reload) * powered;
         if (ch <= 0.02F) return;
         float s = AlphaSettings.scale();
         float flick = 0.9F + 0.1F * Mathf.sin(Time.time * 0.3F + this.id);
         float r = (0.4F + 1.4F * ch) * s;
         Draw.color(BallLightningAnomaly.glow, (0.15F + 0.25F * ch) * flick);
         Fill.circle(hx, hy, r * 1.7F);
         Draw.color(BallLightningAnomaly.body, (0.4F + 0.3F * ch) * flick);
         Fill.circle(hx, hy, r);
         Draw.color(BallLightningAnomaly.core, 0.7F + 0.3F * ch);
         Fill.circle(hx, hy, r * 0.5F);
         if (ch > 0.5F) {
            for (int k = 0; k < 3; k++) {
               int seed = frame * 31 + k * 211 + this.id * 13;
               if (BallLightningAnomaly.hash(seed) < 0.4F) continue;
               float ang = BallLightningAnomaly.hash(seed + 1) * 360.0F;
               float len = r * (1.3F + BallLightningAnomaly.hash(seed + 2));
               fx.layered(hx, hy, hx + Mathf.cosDeg(ang) * len, hy + Mathf.sinDeg(ang) * len, seed + 5, 1.2F, (ch - 0.5F) * 2.0F * 0.7F);
            }
         }
         Drawf.light(hx, hy, (10.0F + 12.0F * ch) * s, BallLightningAnomaly.glow, 0.25F + 0.3F * ch);
      }
   }

}

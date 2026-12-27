package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.pattern.ShootBarrel;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.meta.BuildVisibility;

/**
 * Destroyer: a 2x2 item turret fed with copper, graphite or silicon; fires its two barrels in turn, each every 0.55 s,
 * range 18 blocks. Sprites are cut from duopizdec.ase, on a 128x128 canvas (4 px = 1 world unit) whose centre is the
 * rotation centre, the middle of the head; the base is base002.png (the same as the Demolisher's):
 * - destroyer.png the head (Layer 2); destroyer-barrel-left / -right.png the barrels (Layers 5 and 4), under it.
 * At every shot the barrel that fired kicks back, and the whole head a little.
 * Ammo (per bullet): copper 20, graphite 30, silicon 25 and homing.
 */
public class DestroyerTurret extends ItemTurret {
   /** the two barrels: side offset, world units */
   static final float BARREL_X = 2.25F;
   /** how far the barrels kick back into the head, world units, and for how long, ticks */
   static final float KICK = 2.25F, KICK_TIME = 20.0F;

   /** the tower turns around the middle of the base, its sprites sit this much lower (towards the back), world units */
   static final float LOWER = 2.0F;

   /** left, right */
   final TextureRegion[] barrelRegions = new TextureRegion[2];

   public DestroyerTurret(String name) {
      super(name);
      this.size = 2;
      this.health = 900;
      this.outlineIcon = false; // the sprites have their own outline
      this.requirements(Category.turret, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 50, Items.graphite, 20}));
      this.reload = 16.5F; // each barrel every 0.55 s
      this.range = 144.0F; // 18 blocks
      this.rotateSpeed = 5.0F;
      this.recoil = 0.8F; // a small kick of the whole head
      this.recoilTime = 16.0F;
      this.shootY = 12.5F - LOWER; // the tips of the barrels
      this.inaccuracy = 0.0F;
      this.targetAir = true;
      this.targetGround = true;
      this.shootSound = Sounds.shoot;
      this.ammoUseEffect = Fx.casing2;
      this.ammoPerShot = 1;
      this.maxAmmo = 80;
      // the barrels in turn, left first
      ShootBarrel pattern = new ShootBarrel();
      pattern.barrels = new float[]{-BARREL_X, 0.0F, 0.0F, BARREL_X, 0.0F, 0.0F};
      this.shoot = pattern;

      this.ammo(new Object[]{
         Items.copper, shot(20.0F, 3.4F, Color.valueOf("f9a27a"), Color.valueOf("d99d73")),
         Items.graphite, heavy(),
         Items.silicon, homing()
      });
      this.buildType = () -> new DestroyerBuild();
   }

   /** a regular bullet that just reaches a little past the range */
   static BasicBulletType shot(float damage, float speed, Color front, Color back) {
      BasicBulletType b = new BasicBulletType(speed, damage);
      b.ammoMultiplier = 4.0F; // a unit of ammo is one bullet
      b.width = 8.0F;
      b.height = 11.0F;
      b.lifetime = 150.0F / speed;
      b.frontColor = front;
      b.backColor = back;
      b.hitColor = back;
      b.shootEffect = Fx.shootSmall;
      b.smokeEffect = Fx.shootSmallSmoke;
      b.hitEffect = Fx.hitBulletColor;
      b.despawnEffect = Fx.hitBulletColor;
      return b;
   }

   /** graphite: 30 damage, a heavier bullet */
   static BasicBulletType heavy() {
      BasicBulletType b = shot(30.0F, 3.6F, Color.valueOf("b5b8c9"), Color.valueOf("5e6170"));
      b.width = 9.0F;
      b.height = 13.0F;
      return b;
   }

   /** silicon: 25 damage, turns towards the target */
   static BasicBulletType homing() {
      BasicBulletType b = shot(25.0F, 3.4F, Color.valueOf("eef1ff"), Color.valueOf("8c90a8"));
      b.homingPower = 0.35F;
      b.homingRange = 60.0F;
      b.trailLength = 6;
      b.trailWidth = 1.5F;
      b.trailColor = b.backColor;
      return b;
   }

   public void load() {
      super.load();
      TurretPatch.base002(this);
      this.barrelRegions[0] = Core.atlas.find(this.name + "-barrel-left");
      this.barrelRegions[1] = Core.atlas.find(this.name + "-barrel-right");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      TurretPatch.plan(this, plan, LOWER, this.barrelRegions);
   }

   public class DestroyerBuild extends ItemTurret.ItemTurretBuild {
      int lastCounter;
      /** when each barrel last fired */
      final float[] shotTime = {-100000.0F, -100000.0F};

      public DestroyerBuild() {
         super();
      }

      public void draw() {
         // a shot: the turret counts them, and the count picks the barrel
         if (this.barrelCounter != this.lastCounter) {
            this.shotTime[Math.floorMod(this.barrelCounter - 1, 2)] = Time.time;
            this.lastCounter = this.barrelCounter;
         }
         float c = Mathf.cosDeg(this.rotation), s = Mathf.sinDeg(this.rotation);

         // the whole tower sits lower than the turning point
         float px = -c * LOWER, py = -s * LOWER;
         this.recoilOffset.add(px, py);

         // the barrels go on the head's own layer, right before the head: under their own head, never under a neighbour;
         // they kick back with the head and on top of that by themselves
         float z = Draw.z();
         Draw.z(Layer.turret);
         for (int i = 0; i < 2; i++) {
            float k = (float)Math.pow((double)Mathf.clamp(1.0F - (Time.time - this.shotTime[i]) / KICK_TIME), 1.6D) * KICK;
            Draw.rect(DestroyerTurret.this.barrelRegions[i], this.x + this.recoilOffset.x - c * k, this.y + this.recoilOffset.y - s * k, this.rotation - 90.0F);
         }
         Draw.z(z);

         // base and head; no shadow of the tower
         TurretPatch.shadowOff();
         super.draw();
         TurretPatch.shadowOn();
         this.recoilOffset.sub(px, py);
      }
   }
}

package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.ObjectMap;
import arc.util.Time;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.pattern.ShootBarrel;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.meta.BuildVisibility;

/**
 * Smasher ("Крушитель"): a 2x2 item turret, one step above the Destroyer, same ammo. The two side barrels fire in turn, each
 * every 0.55 s, the Destroyer's bullets; the long middle barrel fires between them every 1.1 s, a bullet of twice the damage.
 * Range 19 blocks.
 * Sprites are 96x96 (4 px = 1 world unit), the centre is the turning point; the base is base002.png:
 * - smasher.png the head without its outline, smasher-barrel-left / -right / -mid.png the barrels without theirs;
 * - smasher-edge-*.png the outlines of these parts. They all go under the parts, so the middle barrel runs into the head
 *   without a line between them.
 */
public class SmasherTurret extends ItemTurret {
   /** the side barrels' offset, and how much further than theirs the tip of the middle barrel is, world units */
   static final float BARREL_X = 3.5F, MID_FORWARD = 2.75F;
   /** how far a barrel kicks back into the head, world units, and for how long, ticks */
   static final float KICK = 2.0F, KICK_TIME = 20.0F;
   /** ticks between the shots of the side barrels; the middle one fires half of that after every 4th */
   static final float STEP = 16.5F;

   /** left, right, middle */
   final TextureRegion[] barrels = new TextureRegion[3], edges = new TextureRegion[3];
   TextureRegion headEdge;
   /** the middle barrel's bullet for each side bullet */
   final ObjectMap<BulletType, BulletType> midBullets = new ObjectMap<>();

   public SmasherTurret(String name) {
      super(name);
      this.size = 2;
      this.health = 1000;
      this.outlineIcon = false; // the sprites have their own outline
      this.requirements(Category.turret, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 80, Items.graphite, 40}));
      this.reload = STEP;
      this.range = 152.0F; // 19 blocks
      this.rotateSpeed = 5.0F;
      this.recoil = 0.8F; // a small kick of the whole head
      this.recoilTime = 16.0F;
      this.shootY = 7.75F; // the tips of the side barrels
      this.inaccuracy = 0.0F;
      this.targetAir = true;
      this.targetGround = true;
      this.shootSound = Sounds.shoot;
      this.ammoUseEffect = Fx.casing2;
      this.ammoPerShot = 1;
      this.maxAmmo = 80;
      // the side barrels in turn, left first
      ShootBarrel pattern = new ShootBarrel();
      pattern.barrels = new float[]{-BARREL_X, 0.0F, 0.0F, BARREL_X, 0.0F, 0.0F};
      this.shoot = pattern;

      this.ammo(new Object[]{
         Items.copper, DestroyerTurret.shot(20.0F, 3.4F, Color.valueOf("f9a27a"), Color.valueOf("d99d73")),
         Items.graphite, DestroyerTurret.heavy(),
         Items.silicon, DestroyerTurret.homing()
      });
      for (Item item : new Item[]{Items.copper, Items.graphite, Items.silicon}) {
         BasicBulletType side = (BasicBulletType)this.ammoTypes.get(item);
         side.lifetime = 158.0F / side.speed; // just past the range
         BasicBulletType mid = (BasicBulletType)side.copy();
         mid.damage = side.damage * 2.0F;
         mid.width = side.width * 1.4F;
         mid.height = side.height * 1.4F;
         mid.shootEffect = Fx.shootBig;
         mid.smokeEffect = Fx.shootBigSmoke;
         this.midBullets.put(side, mid);
      }
      this.buildType = () -> new SmasherBuild();
   }

   public void load() {
      super.load();
      TurretPatch.base002(this);
      String[] parts = {"left", "right", "mid"};
      for (int i = 0; i < 3; i++) {
         this.barrels[i] = Core.atlas.find(this.name + "-barrel-" + parts[i]);
         this.edges[i] = Core.atlas.find(this.name + "-edge-" + parts[i]);
      }
      this.headEdge = Core.atlas.find(this.name + "-edge-head");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      TurretPatch.plan(this, plan, 0.0F, this.edges[0], this.edges[1], this.edges[2], this.headEdge, this.barrels[0], this.barrels[1], this.barrels[2]);
   }

   public class SmasherBuild extends ItemTurret.ItemTurretBuild {
      /** when each barrel last fired: left, right, middle */
      final float[] shotTime = {-100000.0F, -100000.0F, -100000.0F};

      public SmasherBuild() {
         super();
      }

      @Override
      protected void shoot(BulletType type) {
         super.shoot(type);
         this.shotTime[Math.floorMod(this.barrelCounter - 1, 2)] = Time.time;
         BulletType mid = SmasherTurret.this.midBullets.get(type);
         if (mid != null && Math.floorMod(this.barrelCounter, 4) == 0) {
            Time.run(STEP / 2.0F, () -> {
               if (!this.isValid()) return;
               this.queuedBullets++; // bullet() takes one off
               this.bullet(mid, 0.0F, MID_FORWARD, 0.0F, null);
               this.shotTime[2] = Time.time;
            });
         }
      }

      float kick(int i) {
         return (float)Math.pow((double)Mathf.clamp(1.0F - (Time.time - this.shotTime[i]) / KICK_TIME), 1.6D) * KICK;
      }

      void part(TextureRegion region, float back) {
         Draw.rect(region, this.x + this.recoilOffset.x - Mathf.cosDeg(this.rotation) * back, this.y + this.recoilOffset.y - Mathf.sinDeg(this.rotation) * back, this.rotation - 90.0F);
      }

      public void draw() {
         // the outlines and the barrels go on the head's own layer, right before the head: never under a neighbour's
         float z = Draw.z();
         Draw.z(Layer.turret);
         for (int i = 0; i < 3; i++) this.part(SmasherTurret.this.edges[i], this.kick(i));
         this.part(SmasherTurret.this.headEdge, 0.0F);
         for (int i = 0; i < 3; i++) this.part(SmasherTurret.this.barrels[i], this.kick(i));
         Draw.z(z);

         // base and head; no shadow of the tower
         TurretPatch.shadowOff();
         super.draw();
         TurretPatch.shadowOn();
      }
   }
}

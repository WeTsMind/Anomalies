package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.ai.Pathfinder;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.Effect;
import mindustry.entities.Mover;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Bullet;
import mindustry.gen.Groups;
import mindustry.gen.Posc;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.meta.BuildVisibility;

/**
 * Mine thrower: a 2x2 item turret that scatters mines in the way of ground enemies. A mine flies for {@link #FLY} ticks,
 * lies on the ground and goes off when a ground enemy steps on it; an old mine just fizzles out. With nobody in range the
 * turret lays a minefield in advance (up to {@link #FIELD} mines in its range, mostly on the way of the waves), these mines lie
 * for {@link #LIE_FIELD} ticks; mines thrown at an enemy lie for {@link #LIE} ticks.
 * Sprites are cut from mine-turret.ase, on an 80x80 canvas (4 px = 1 world unit) whose centre is the rotation centre:
 * mine-turret (body), -arms, -claw-left / -claw-right (spread at the shot), the three -outline sprites under them, -loaded (the
 * mine in the claws), -mine (the thrown mine), -base, -preview, -icon.
 */
public class MineTurret extends ItemTurret {
   /** ticks a mine flies */
   static final float FLY = 40.0F;
   /** ticks a mine thrown at an enemy lies on the ground */
   static final float LIE = 40.0F * 60.0F;
   /** ticks a mine laid in advance lies on the ground */
   static final float LIE_FIELD = 300.0F * 60.0F;
   /** no more mines are laid in advance when the team has this many in the range of the turret */
   static final int FIELD = 24;
   /** the least distance between mines laid in advance, world units */
   static final float GAP = 20.0F;
   /** how far around the target the mines fall, world units */
   static final float SCATTER = 24.0F;
   /** how far the mine sits in front of the rotation centre, world units */
   static final float MINE_Y = 3.75F;
   /** how far each claw moves outward at the shot, world units */
   static final float SPREAD = 1.0F;

   TextureRegion armsRegion, clawLeft, clawRight, bodyOutline, clawLeftOutline, clawRightOutline, mineRegion, loadedRegion;

   public MineTurret(String name) {
      super(name);
      this.size = 2;
      this.health = 640;
      this.outlineIcon = false; // the outline is in its own sprites
      this.requirements(Category.turret, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 100, Items.graphite, 60, Items.titanium, 40}));
      this.reload = 75.0F;
      this.range = 176.0F; // 22 blocks
      this.minRange = 24.0F;
      this.rotateSpeed = 5.0F;
      this.recoil = 1.0F;
      this.recoilTime = 30.0F;
      this.shootY = MINE_Y;
      this.targetAir = false;
      this.targetGround = true;
      this.targetBlocks = false; // a mine only reacts to units
      this.shootSound = Sounds.shootArtillerySmall;
      this.maxAmmo = 20;

      this.ammo(new Object[]{
         Items.graphite, new MineBullet(60.0F, 22.0F, 1.0F, Fx.flakExplosionBig),
         Items.blastCompound, new MineBullet(130.0F, 34.0F, 2.0F, Fx.blastExplosion)
      });
      this.buildType = () -> new MineBuild();
   }

   public void load() {
      super.load();
      this.armsRegion = Core.atlas.find(this.name + "-arms");
      this.clawLeft = Core.atlas.find(this.name + "-claw-left");
      this.clawRight = Core.atlas.find(this.name + "-claw-right");
      this.bodyOutline = Core.atlas.find(this.name + "-body-outline");
      this.clawLeftOutline = Core.atlas.find(this.name + "-claw-left-outline");
      this.clawRightOutline = Core.atlas.find(this.name + "-claw-right-outline");
      this.mineRegion = Core.atlas.find(this.name + "-mine");
      this.loadedRegion = Core.atlas.find(this.name + "-loaded");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      TurretPatch.plan(this, plan, 0.0F, this.bodyOutline, this.clawLeftOutline, this.clawRightOutline);
      float rot = plan.rotation * 90.0F;
      Draw.rect(this.armsRegion, plan.drawx(), plan.drawy(), rot - 90.0F);
      Draw.rect(this.clawLeft, plan.drawx(), plan.drawy(), rot - 90.0F);
      Draw.rect(this.clawRight, plan.drawx(), plan.drawy(), rot - 90.0F);
      Draw.rect(this.loadedRegion, plan.drawx() + Mathf.cosDeg(rot) * MINE_Y, plan.drawy() + Mathf.sinDeg(rot) * MINE_Y, rot - 90.0F);
   }

   public class MineBuild extends ItemTurret.ItemTurretBuild {
      /** laying the field: a spot is chosen in targetPos */
      boolean laying;
      /** when to look for the next spot, and to trace the way of the waves again (Time.time) */
      float nextLook, nextTrace;
      /** the tiles in range the waves walk over */
      final Seq<Tile> way = new Seq<>();

      public MineBuild() {
         super();
      }

      @Override
      public void updateTile() {
         super.updateTile();
         // an enemy, a player or a processor goes first; the server alone lays the field, the mines themselves are sent to everyone
         if (Vars.net.client() || !this.hasAmmo() || this.validateTarget()) {
            this.laying = false;
            return;
         }
         if (!this.laying) {
            if (Time.time < this.nextLook && this.nextLook - Time.time <= 60.0F) return;
            this.nextLook = Time.time + 30.0F;
            if (!this.findFieldSpot()) return;
            this.targetPos.set(Tmp.v1);
            this.laying = true;
         }
         float angle = this.angleTo(this.targetPos.x, this.targetPos.y);
         this.turnToTarget(angle);
         if (Angles.within(this.rotation, angle, 2.0F) && this.reloadCounter >= MineTurret.this.reload) {
            this.updateShooting(); // calls bullet(), which reads "laying"
            this.laying = false;
         }
      }

      /** a free spot for the field, goes to Tmp.v1; false when the field is full or there is no room */
      boolean findFieldSpot() {
         Seq<Bullet> mines = new Seq<>();
         for (Bullet b : Groups.bullet) {
            if (b.team == this.team && b.type instanceof MineBullet && this.within(b.aimX, b.aimY, this.range())) mines.add(b);
         }
         if (mines.size >= FIELD) return false;

         if (Time.time >= this.nextTrace || this.nextTrace - Time.time > 1200.0F) {
            this.nextTrace = Time.time + 600.0F;
            this.traceWay();
         }
         for (int i = 0; i < 40; i++) {
            if (i < 25 && this.way.any()) {
               Tile w = this.way.random();
               Tmp.v1.set(w.worldx() + Mathf.range(12.0F), w.worldy() + Mathf.range(12.0F));
            } else {
               Tmp.v1.setToRandomDirection().scl(Mathf.sqrt(Mathf.random()) * this.range()).add(this.x, this.y);
            }
            if (!this.within(Tmp.v1, this.range()) || this.within(Tmp.v1, MineTurret.this.minRange)) continue;
            Tile tile = Vars.world.tileWorld(Tmp.v1.x, Tmp.v1.y);
            // not on buildings, not in walls, not where nobody can walk
            if (tile == null || tile.solid() || tile.build != null || tile.floor().isDeep()) continue;
            if (mines.contains(b -> Mathf.within(b.aimX, b.aimY, Tmp.v1.x, Tmp.v1.y, GAP))) continue;
            return true;
         }
         return false;
      }

      /** follows the ground path of the waves from every enemy spawn to the core and keeps the tiles in range */
      void traceWay() {
         this.way.clear();
         if (this.team == Vars.state.rules.waveTeam) return;
         Pathfinder.Flowfield field = Vars.pathfinder.getField(Vars.state.rules.waveTeam, Pathfinder.costGround, Pathfinder.fieldCore);
         for (Tile spawn : Vars.spawner.getSpawns()) {
            Tile tile = spawn;
            for (int i = 0; i < 1500; i++) {
               Tile next = Vars.pathfinder.getTargetTile(tile, field);
               if (next == null || next == tile) break;
               tile = next;
               if (this.within(tile, this.range())) this.way.add(tile);
            }
         }
      }

      /** aims where a walking target will be when the mine lands */
      @Override
      public void targetPosition(Posc pos) {
         if (!this.hasAmmo() || pos == null) return;
         this.targetPos.set(pos.x(), pos.y());
         if (pos instanceof Unit) this.targetPos.add(((Unit)pos).vel.x * FLY, ((Unit)pos).vel.y * FLY);
      }

      /** the server picks where the mine falls and sends it to everyone, so all players see it in the same place */
      @Override
      protected void bullet(BulletType type, float xOffset, float yOffset, float angleOffset, Mover mover) {
         this.queuedBullets--;
         if (this.dead) return;

         float mx = this.x + Mathf.cosDeg(this.rotation) * MINE_Y, my = this.y + Mathf.sinDeg(this.rotation) * MINE_Y;
         this.curRecoil = 1.0F;
         this.heat = 1.0F;
         this.totalShots++;
         MineTurret.this.shootSound.at(mx, my, Mathf.random(0.9F, 1.1F));
         if (Vars.net.client()) return;

         if (this.laying) Tmp.v1.set(this.targetPos);
         else this.pickSpot();
         float dst = Mathf.dst(mx, my, Tmp.v1.x, Tmp.v1.y);
         float life = (FLY + (this.laying ? LIE_FIELD : LIE)) / type.lifetime;
         type.createNet(this.team, mx, my, Mathf.angle(Tmp.v1.x - mx, Tmp.v1.y - my), -1.0F, dst / (FLY * type.speed), life);
      }

      /** a random point near the aim, in range and not inside a wall or a building; goes to Tmp.v1 */
      void pickSpot() {
         for (int i = 0; i < 12; i++) {
            Tmp.v1.set(this.targetPos).sub(this.x, this.y);
            Tmp.v2.setToRandomDirection().scl(Mathf.sqrt(Mathf.random()) * SCATTER);
            Tmp.v1.add(Tmp.v2).clamp(MineTurret.this.minRange, this.range()).add(this.x, this.y);
            Tile tile = Vars.world.tileWorld(Tmp.v1.x, Tmp.v1.y);
            if (tile != null && !tile.solid()) return;
         }
      }

      @Override
      public void draw() {
         float dx = this.x + this.recoilOffset.x, dy = this.y + this.recoilOffset.y, rot = this.rotation - 90.0F;
         float open = Interp.smooth.apply(Mathf.clamp(this.curRecoil)) * SPREAD;
         float cx = Mathf.cosDeg(rot) * open, cy = Mathf.sinDeg(rot) * open; // sideways, to the right of the turret

         float z = Draw.z();
         Draw.z(Layer.turret);
         Draw.rect(MineTurret.this.bodyOutline, dx, dy, rot);
         Draw.rect(MineTurret.this.clawLeftOutline, dx - cx, dy - cy, rot);
         Draw.rect(MineTurret.this.clawRightOutline, dx + cx, dy + cy, rot);
         Draw.z(z);

         TurretPatch.shadowOff();
         super.draw(); // the base and the body
         TurretPatch.shadowOn();

         Draw.z(Layer.turret);
         Draw.rect(MineTurret.this.armsRegion, dx, dy, rot);
         Draw.rect(MineTurret.this.clawLeft, dx - cx, dy - cy, rot);
         Draw.rect(MineTurret.this.clawRight, dx + cx, dy + cy, rot);
         // the next mine grows in the claws while the turret reloads
         float grow = this.hasAmmo() ? Interp.pow2Out.apply(Mathf.clamp(this.reloadCounter / MineTurret.this.reload)) : 0.0F;
         if (grow > 0.01F) {
            TextureRegion m = MineTurret.this.loadedRegion;
            Draw.rect(m, dx + Mathf.cosDeg(this.rotation) * MINE_Y, dy + Mathf.sinDeg(this.rotation) * MINE_Y, m.width * m.scl() * grow, m.height * m.scl() * grow, rot);
         }
         Draw.z(z);
      }
   }

   /** a mine: harmless in the air, then lies still until a ground enemy steps on it */
   public class MineBullet extends BulletType {
      /** how close to the edge of a unit it goes off, world units */
      static final float TRIGGER = 5.0F;

      public MineBullet(float damage, float radius, float ammoMultiplier, Effect explosion) {
         super(1.0F, 0.0F);
         this.lifetime = FLY + LIE;
         this.splashDamage = damage;
         this.splashDamageRadius = radius;
         this.ammoMultiplier = ammoMultiplier;
         // nothing touches it: no hits on the way, no point defence, no shields
         this.collides = false;
         this.collidesTiles = false;
         this.collidesAir = false; // the explosion does not reach flying units
         this.collidesGround = true;
         this.hittable = false;
         this.reflectable = false;
         this.absorbable = false;
         this.hitEffect = explosion;
         this.hitSound = Sounds.explosion;
         this.hitShake = 2.0F;
         this.hitColor = Pal.lightOrange;
         this.despawnEffect = Fx.none;
         this.shootEffect = Fx.none;
         this.smokeEffect = Fx.none;
         this.lightRadius = 0.0F;
      }

      /** aimX, aimY: where the mine will lie */
      @Override
      public void init(Bullet b) {
         super.init(b);
         b.aimX = b.originX + b.vel.x * FLY;
         b.aimY = b.originY + b.vel.y * FLY;
      }

      @Override
      public void update(Bullet b) {
         if (b.time < FLY) return;
         if (!b.vel.isZero()) {
            // landed: exactly the flight distance from the start, whatever the frame rate
            b.set(b.aimX, b.aimY);
            b.vel.setZero();
            Fx.smoke.at(b.x, b.y);
         }

         boolean[] stepped = {false};
         float reach = TRIGGER + 40.0F; // the search box also has to cover the middle of a big unit
         Units.nearbyEnemies(b.team, b.x - reach, b.y - reach, reach * 2.0F, reach * 2.0F, u -> {
            if (!stepped[0] && !u.dead && u.checkTarget(false, true) && u.targetable(b.team) && u.within(b, TRIGGER + u.hitSize / 2.0F)) stepped[0] = true;
         });
         if (stepped[0]) {
            this.hit(b);
            b.hit = true; // no second explosion from despawned()
            b.remove();
         }
      }

      /** too old: a puff of smoke, no explosion */
      @Override
      public void despawned(Bullet b) {
         Fx.smoke.at(b.x, b.y);
      }

      /** the mines have no owner, so the block damage rule of the team is applied here */
      @Override
      public float damageMultiplier(Bullet b) {
         return Vars.state.rules.blockDamage(b.team);
      }

      @Override
      public void draw(Bullet b) {
         TextureRegion m = MineTurret.this.mineRegion;
         float fly = Mathf.clamp(b.time / FLY);
         float scl = 1.0F + Mathf.sin(fly * Mathf.pi) * 0.5F; // looks higher in the middle of the flight
         float fade = Mathf.clamp((b.lifetime - b.time) / 60.0F);
         Draw.z(fly < 1.0F ? Layer.bullet : Layer.blockOver);
         Draw.color(Color.white, fade);
         Draw.rect(m, b.x, b.y, m.width * m.scl() * scl, m.height * m.scl() * scl, fly * 180.0F + Mathf.randomSeed(b.id, 0.0F, 90.0F));
         Draw.color();
      }
   }
}

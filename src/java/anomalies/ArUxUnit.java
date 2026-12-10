package anomalies;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.entities.Leg;
import mindustry.entities.bullet.ContinuousFlameBulletType;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.LegsUnit;
import mindustry.gen.Legsc;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.Turret;

/**
 * Arux: upgrade of Alloy in the Multiplicative Reconstructor.
 * Sprites are cut from one 160x160 canvas (arux.ase, 4 px = 1 world unit); the unit centre is the centre of arux.png.
 * - the yellow laser (the Sublimate flame in yellow) comes out of the slit in the middle of the hull,
 * - the cannon sits in the slit and turns towards the target, it fires the regular ball lightning,
 *   its white rear part is painted in the team colour and turns together with the cannon,
 * - two shockers under the hull: a short yellow lightning strike like the ball lightning one (3 tiles), they jerk back a little after every shot,
 * - six legs (three per side), every leg is three sprites lying on top of each other:
 *   foot (bottom), upper part (hub) over the foot, the middle part over the hub, the hull over everything.
 */
public class ArUxUnit extends UnitType {
   /** cannon centre, world units from the unit centre (forward = +y) */
   static final float CANNON_Y = -1.75F;
   /** the laser starts at the beginning of the cut in the hull (marked by the user), 17 px above the hull centre (the red dot of the user's picture) */
   static final float LASER_Y = 4.25F;
   static final Color yellow = Color.valueOf("ffd21f");
   /** centre of the leg hub, distance from the hip along the leg */
   static final float HUB_ARC = 3.0F;
   /** the middle part starts this far in front of the hub centre (4.5 px in arux.ase) */
   static final float MID_START = 1.125F;
   TextureRegion cannonTeam;
   TextureRegion hubRegion;
   TextureRegion midRegion;

   public ArUxUnit(String name) {
      super(name);
      this.constructor = LegsUnit::create;
      this.alwaysUnlocked = true;
      this.health = 1100.0F;
      this.armor = 8.0F;
      this.speed = 0.55F;
      this.accel = 0.2F;
      this.drag = 0.11F;
      this.hitSize = 18.0F;
      this.rotateSpeed = 3.5F;
      this.faceTarget = true;
      this.outlines = false;
      this.drawCell = false;
      this.targetAir = true;
      // six legs: 3 per side (front, middle, rear)
      this.hovering = true;
      this.allowLegStep = true;
      // climbs over walls, so it is drawn above bridges and power beams (like the vanilla leg units)
      this.groundLayer = Layer.legUnit;
      this.legCount = 6;
      this.legLength = 15.5F;
      this.legBaseOffset = 5.0F;
      // gait of Alloy: legs locked to the hull, continuous stepping, two tripods of three legs
      this.lockLegBase = true;
      this.legContinuousMove = true;
      this.legGroupSize = 3;
      this.legMoveSpace = 1.0F;
      this.legForwardScl = 0.7F;
      this.legStraightness = 0.25F;
      this.legMaxLength = 1.1F;
      this.legMinLength = 0.2F;
      this.legLengthScl = 0.96F;

      // 1) the laser: the Sublimate flame (same bullet type), yellow, 5 tiles long, 260 damage per second, wide beam with a smooth taper to a point. It must be a fresh bullet (not a copy of the
      // turret's one): a copy is never loaded by the game and draws the "Oh no" missing texture.
      ArUxLaser flame = new ArUxLaser();
      flame.damage = 260.0F / 12.0F; // hits every 5 ticks: 12 hits per second = 260 damage per second
      flame.length = 40.0F; // 5 tiles
      flame.knockback = 1.0F;
      flame.pierceCap = 1; // the first block (or unit) on the way ends the beam, like the Sublimate flame
      setBool(flame, "laserAbsorb", false); // otherwise the engine ignores pierceCap and the damage goes through the blocks
      flame.buildingDamageMultiplier = 1.0F;
      flame.colors = new Color[]{
         Color.valueOf("ff9e2f").a(0.55F), Color.valueOf("ffc83a").a(0.7F), Color.valueOf("ffe14a").a(0.8F), Color.valueOf("fff2a8"), Color.white};
      flame.lightColor = yellow;
      flame.hitColor = yellow;
      flame.lifetime = 120.0F; // kept alive by the weapon while the fire button is held
      float laserLen = flame.length;
      this.range = laserLen;
      this.maxRange = laserLen;
      Weapon laser = new Weapon();
      laser.x = 0.0F;
      laser.y = LASER_Y;
      laser.shootY = 0.0F;
      laser.mirror = false;
      laser.rotate = false;
      laser.continuous = true;
      laser.alwaysContinuous = true; // the laser stays on as long as the fire button is held
      laser.reload = 30.0F; // short pause after release
      laser.recoil = 0.0F;
      laser.shootSound = soundOf(Blocks.sublimate, Sounds.shoot);
      // the humming of the Sublimate while the beam burns (the loop is played by the weapon for as long as it fires)
      setObj(laser, "loopSound", loopOf(Blocks.sublimate));
      setField(laser, "loopSoundVolume", loopVolumeOf(Blocks.sublimate));
      laser.bullet = flame;
      this.weapons.add(laser);

      // 2) the cannon in the slit: turns towards the target, fires the regular ball lightning (the one of the Anomaly Turret)
      Weapon cannon = new Weapon("anomalies-arux-cannon") {
         @Override
         public void draw(Unit unit, WeaponMount mount) {
            float z = Draw.z();
            super.draw(unit, mount);
            // the white rear part is painted in the team colour and turns together with the cannon
            ArUxUnit type = (ArUxUnit)unit.type;
            float base = unit.rotation - 90.0F;
            float wr = base + mount.rotation;
            float wx = unit.x + Angles.trnsx(base, this.x, this.y);
            float wy = unit.y + Angles.trnsy(base, this.x, this.y);
            Draw.z(z + this.layerOffset); // right after the cannon, on its layer (see UnitZ)
            Draw.color(TeamTint.cell(unit));
            Draw.rect(type.cannonTeam, wx, wy, wr);
            Draw.reset();
            Draw.z(z);
         }
      };
      cannon.x = 0.0F;
      cannon.y = CANNON_Y;
      cannon.shootY = 5.0F; // half of the cannon length (39 px)
      cannon.mirror = false;
      cannon.rotate = true;
      cannon.rotateSpeed = 8.0F;
      cannon.recoil = 0.0F;
      cannon.shootCone = 15.0F;
      cannon.reload = 120.0F;
      cannon.shootSound = cannonSound();
      cannon.ejectEffect = Fx.none;
      AnomalyTurret.OrbShot ball = new AnomalyTurret.OrbShot();
      ball.rangeOverride = 110.0F;
      cannon.bullet = ball;
      this.weapons.add(cannon);

      // 3) shockers under the hull: short yellow lightning (3 tiles), a small jerk back after the shot
      Weapon shocker = new Weapon("anomalies-arux-shocker");
      shocker.x = 2.875F; // the prongs at the front edge of the hull (new arux.ase)
      shocker.y = 7.625F;
      shocker.shootY = 2.5F;
      shocker.mirror = true;
      shocker.alternate = false; // both shockers fire together
      shocker.rotate = false;
      shocker.top = false; // lies under the hull, only the tips look out
      shocker.shootCone = 40.0F;
      shocker.reload = 36.0F;
      shocker.recoil = 1.5F; // small jerk back, they stay visible
      shocker.recoilTime = 10.0F;
      shocker.shootSound = soundOf(Blocks.arc, Sounds.shoot);
      shocker.bullet = new ShockBolt(122.0F);
      this.weapons.add(shocker);
   }

   /** The own shot sound of the cannon (sounds/arux-cannon.ogg in the mod), falls back to the regular shot if it cannot be loaded. */
   static Sound cannonSound() {
      try {
         Sound snd = Vars.tree.loadSound("arux-cannon");
         if (snd != null) return snd;
      } catch (Throwable ignored) {
      }
      return Sounds.shoot;
   }

   /** The looping sound of a turret (the Sublimate hum); the torch sound when the turret has none. */
   static Sound loopOf(Block turret) {
      try {
         Object v = turret.getClass().getField("loopSound").get(turret);
         if (v instanceof Sound && v != Sounds.none) return (Sound)v;
      } catch (Throwable ignored) {
      }
      try {
         Object v = Sounds.class.getField("torch").get(null);
         if (v instanceof Sound) return (Sound)v;
      } catch (Throwable ignored) {
      }
      return Sounds.none;
   }

   static float loopVolumeOf(Block turret) {
      try {
         float v = turret.getClass().getField("loopSoundVolume").getFloat(turret);
         if (v > 0.0F) return Math.max(v, 1.0F);
      } catch (Throwable ignored) {
      }
      return 1.0F;
   }

   static void setObj(Object target, String name, Object value) {
      try {
         target.getClass().getField(name).set(target, value);
      } catch (Throwable ignored) {
      }
   }

   static void setBool(Object target, String name, boolean value) {
      try {
         target.getClass().getField(name).setBoolean(target, value);
      } catch (Throwable ignored) {
      }
   }

   /** Sets a float field by name; silently does nothing when the field does not exist in this game version. */
   static void setField(Object target, String name, float value) {
      try {
         target.getClass().getField(name).setFloat(target, value);
      } catch (Throwable ignored) {
      }
   }

   /** Shoot sound of a vanilla turret (falls back to the given sound). */
   static Sound soundOf(Block turret, Sound fallback) {
      try {
         if (turret instanceof Turret) {
            Sound snd = ((Turret)turret).shootSound;
            if (snd != null) return snd;
         }
      } catch (Throwable ignored) {
      }
      return fallback;
   }

   public void load() {
      super.load();
      this.cannonTeam = Core.atlas.find(this.name + "-cannon-team");
      // legs are drawn by the game itself, exactly like Alloy. Foot and the middle chevron
      // (both leg segments) come from the game; the hub (first part) is drawn over them next to the hull, see drawHubs()
      this.legRegion = Core.atlas.find("clear"); // the middle part and the hub are drawn by drawHubs(), the game only draws the foot
      this.legBaseRegion = Core.atlas.find("clear");
      this.midRegion = Core.atlas.find(this.name + "-leg-mid");
      this.hubRegion = Core.atlas.find(this.name + "-leg-upper");
      this.baseJointRegion = Core.atlas.find("clear"); // the hub is drawn by drawHubs() below, not under the hull
      this.footRegion = Core.atlas.find(this.name + "-leg-foot");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   public void draw(Unit unit) {
      super.draw(unit);
      drawHubs(unit);
   }

   /**
    * The first two parts of every leg. The middle part starts exactly under the hub (its rear end is anchored in the centre of the hub, so
    * it comes out from under it) and is stretched to the foot; the hub lies over it. Every leg has its own thin z band, so neighbouring
    * legs never cut through each other. All of it is over the foot (the game draws it at z - 0.02) and under the hull (z).
    */
   void drawHubs(Unit unit) {
      if (!(unit instanceof Legsc) || this.hubRegion == null || !this.hubRegion.found() || this.midRegion == null || !this.midRegion.found()) return;
      Leg[] legs = ((Legsc)unit).legs();
      if (legs == null) return;
      float z = unit.elevation > 0.5F ? (this.lowAltitude ? Layer.flyingUnitLow : Layer.flyingUnit) : this.groundLayer;
      for (int i = 0; i < legs.length; ++i) {
         Leg leg = legs[i];
         float fx = leg.base.x, fy = leg.base.y;
         float jx = leg.joint.x, jy = leg.joint.y;
         float toFoot = Angles.angle(unit.x, unit.y, fx, fy);
         float hx = unit.x + Angles.trnsx(toFoot, this.legBaseOffset);
         float hy = unit.y + Angles.trnsy(toFoot, this.legBaseOffset);
         float l1 = Mathf.dst(hx, hy, jx, jy);
         float a, px, py;
         if (HUB_ARC <= l1) {
            a = Angles.angle(hx, hy, jx, jy);
            px = hx + Angles.trnsx(a, HUB_ARC);
            py = hy + Angles.trnsy(a, HUB_ARC);
         } else {
            a = Angles.angle(jx, jy, fx, fy);
            px = jx + Angles.trnsx(a, HUB_ARC - l1);
            py = jy + Angles.trnsy(a, HUB_ARC - l1);
         }
         float zi = z - 0.009F + 0.0006F * i;
         // first part: the hub
         Draw.z(zi);
         Draw.rect(this.hubRegion, px, py, this.hubRegion.width * Draw.scl, this.hubRegion.height * Draw.scl, a);
         // middle part over the hub (as in arux.ase): from just in front of the hub centre to the foot
         float ang = Angles.angle(px, py, fx, fy);
         float sx = px + Angles.trnsx(ang, MID_START), sy = py + Angles.trnsy(ang, MID_START);
         float len = Mathf.dst(sx, sy, fx, fy);
         Draw.z(zi + 0.0003F);
         Draw.rect(this.midRegion, (sx + fx) * 0.5F, (sy + fy) * 0.5F, Math.max(len, 1.0F), this.midRegion.height * Draw.scl, ang);
      }
      Draw.reset();
   }
}

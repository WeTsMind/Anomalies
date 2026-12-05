package anomalies;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.StatusEffects;
import mindustry.entities.Units;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.graphics.Shaders;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.meta.BuildVisibility;

import arc.struct.Seq;

/**
 * Minigun: a 3x3 turret that can stand on top of other blocks (see {@link TurretMounts}). This block is what the build
 * menu shows and what the stats come from; the turret in the world is a {@link MountedTurret}.
 * Fires its three barrels in turn (1, 2, 3, 1 ...), one shot every 0.5 s. The barrel that fired kicks back, the side
 * wings swing 25 degrees outwards while it shoots, and after 10 s of non-stop fire the barrels start to glow.
 */
public class MinigunTurret extends ItemTurret {
   /** sprites, each one the full 128x128 canvas centred on the turret */
   public TextureRegion baseRegion, bodyRegion;
   public TextureRegion[] gunRegions = new TextureRegion[3], wingRegions = new TextureRegion[2];

   /** barrel muzzles, world units from the centre: x to the right, y forward (sprite pixels / 4) */
   public static final float[] GUN_X = {-3.75F, 0.0F, 3.75F};
   public static final float GUN_Y = 15.0F;
   /** wing hinge points (sprite pixels, canvas 128) and their outward swing */
   // hinged on the inner edge, about a half of the way back (wings span y 61..108): the front ends open outwards only
   // a little, the back ends go under the body, so the wing stays on the turret
   public static final float[][] WING_PIVOT = {{43.0F, 88.0F}, {85.0F, 88.0F}};
   public static final float WING_ANGLE = 25.0F;

   public float mountHealth = 1600.0F;
   public float barrelRecoil = 1.25F;
   /** ticks of non-stop fire before the barrels start to heat up */
   public float heatDelay = 600.0F;

   public MinigunTurret(String name) {
      super(name);
      this.requirements(Category.turret, BuildVisibility.shown,
            ItemStack.with(Items.tungsten, 120, AnomalyMod.gold, 50, Items.silicon, 20, Items.lead, 30));
      this.size = 3;
      this.health = (int)this.mountHealth;
      this.range = 20 * Vars.tilesize;
      // 7 shots per second
      this.reload = 60.0F / 7.0F;
      this.rotateSpeed = 6.0F;
      this.maxAmmo = 100;
      this.inaccuracy = 2.0F;
      // heavy shot: the tank cannon sound, mixed with a quieter duo crack in MountedTurret.shoot
      this.shootSound = Sounds.shootTank;
      this.targetAir = true;
      this.targetGround = true;
      this.buildType = MinigunBuild::new;
      // can be turned with R while placing: the direction it faces once built
      this.rotate = true;
      this.drawArrow = false;

      float speed = 8.0F;
      float life = this.range / speed + 2.0F;

      // tungsten: plain heavy slug
      BasicBulletType tungsten = new BasicBulletType(speed, 76.0F);
      tungsten.width = 9.0F;
      tungsten.height = 13.0F;
      tungsten.lifetime = life;
      tungsten.ammoMultiplier = 2.0F;
      tungsten.shootEffect = Fx.shootBig;
      tungsten.smokeEffect = Fx.shootBigSmoke;

      // pyratite: sets targets on fire
      BasicBulletType pyratite = new BasicBulletType(speed, 65.0F);
      pyratite.width = 9.0F;
      pyratite.height = 13.0F;
      pyratite.lifetime = life;
      pyratite.ammoMultiplier = 2.0F;
      pyratite.frontColor = Pal.lightishOrange;
      pyratite.backColor = Pal.lightOrange;
      pyratite.status = StatusEffects.burning;
      pyratite.statusDuration = 60.0F * 4.0F;
      pyratite.makeFire = true;
      pyratite.incendAmount = 1;
      pyratite.incendChance = 0.6F;
      pyratite.incendSpread = 6.0F;
      pyratite.hitEffect = Fx.hitFlameSmall;
      pyratite.shootEffect = Fx.shootBig;
      pyratite.smokeEffect = Fx.shootBigSmoke;

      // quartz glass: bursts into 8 shards on hit
      BasicBulletType shard = new BasicBulletType(4.0F, 20.0F);
      shard.width = 5.0F;
      shard.height = 8.0F;
      shard.lifetime = 12.0F;
      shard.frontColor = Color.valueOf("f2fbff");
      shard.backColor = Color.valueOf("9fc7e8");
      shard.hitEffect = Fx.hitBulletSmall;
      shard.despawnEffect = Fx.hitBulletSmall;

      BasicBulletType glass = new BasicBulletType(speed, 48.0F);
      glass.width = 9.0F;
      glass.height = 13.0F;
      glass.lifetime = life;
      glass.ammoMultiplier = 2.0F;
      glass.frontColor = Color.valueOf("f2fbff");
      glass.backColor = Color.valueOf("9fc7e8");
      glass.fragBullets = 8;
      glass.fragBullet = shard;
      glass.fragRandomSpread = 0.0F;
      glass.fragSpread = 45.0F;
      glass.fragAngle = 0.0F;
      glass.shootEffect = Fx.shootBig;
      glass.smokeEffect = Fx.shootBigSmoke;

      // blast compound: 25 damage explosion, 4 tiles across the radius, throws units away
      BasicBulletType blast = new BasicBulletType(speed, 65.0F) {
         @Override
         public void hit(Bullet b, float x, float y) {
            super.hit(b, x, y);
            float r = this.splashDamageRadius;
            Units.nearbyEnemies(b.team, x, y, r, u -> {
               float dst = u.dst(x, y);
               if (dst > r) return;
               Vec2 push = Tmp.v3.set(u.x - x, u.y - y);
               if (push.isZero()) push.set(1.0F, 0.0F).rotate(Mathf.random(360.0F));
               // the same throw speed for light and heavy units, a bit weaker at the edge of the blast
               push.setLength(u.mass() * 3.0F * (1.0F - dst / r * 0.5F));
               u.impulse(push);
            });
         }
      };
      blast.width = 10.0F;
      blast.height = 14.0F;
      blast.lifetime = life;
      blast.ammoMultiplier = 2.0F;
      blast.frontColor = Pal.missileYellow;
      blast.backColor = Pal.missileYellowBack;
      blast.splashDamage = 25.0F;
      blast.splashDamageRadius = 4 * Vars.tilesize;
      blast.hitEffect = Fx.blastExplosion;
      blast.despawnEffect = Fx.blastExplosion;
      blast.shootEffect = Fx.shootBig;
      blast.smokeEffect = Fx.shootBigSmoke;

      this.ammo(Items.pyratite, pyratite, AnomalyMod.quartzGlass, glass, Items.tungsten, tungsten, Items.blastCompound, blast);
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      for (int i = 0; i < 3; i++) this.gunRegions[i] = Core.atlas.find(this.name + "-gun" + (i + 1));
      for (int i = 0; i < 2; i++) this.wingRegions[i] = Core.atlas.find(this.name + "-wing" + (i + 1));
   }

   @Override
   public arc.graphics.g2d.TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }


   @Override
   public String getDisplayName(mindustry.world.Tile tile) {
      return this.localizedName;
   }

   @Override
   public TextureRegion getDisplayIcon(mindustry.world.Tile tile) {
      return this.uiIcon;
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, arc.util.Eachable<BuildPlan> list) {
      // the sprite faces up (rotation 1)
      Draw.rect(this.region, plan.drawx(), plan.drawy(), plan.rotation * 90.0F - 90.0F);
   }

   /**
    * The game's own placement check asks the NEW block whether it may stand over an existing one
    * (Building.canBeReplaced -> newBlock.canReplace(oldBlock)), and then also demands that the old block lies fully
    * inside the new one. So saying "yes" here lets the minigun go over the player's own blocks of up to 3x3 that fit
    * fully under it, with any input handler (other mods replace the input too). It never really replaces them: the
    * plan is taken over by TurretMounts.
    */
   @Override
   public boolean canReplace(mindustry.world.Block other) {
      if (other == this || other.size > 3) return false;
      if (other instanceof mindustry.world.blocks.storage.CoreBlock || other instanceof MountPart
            || other instanceof mindustry.world.blocks.ConstructBlock) {
         return false;
      }
      return true;
   }

   /** the rest of the rules: not over another minigun, not over cores or enemy blocks, floor buildable */
   @Override
   public boolean canPlaceOn(mindustry.world.Tile tile, mindustry.game.Team team, int rotation) {
      return TurretMounts.validMount(team, tile.x, tile.y);
   }

   /** a minigun still being built: the usual build shader over its icon */
   public void drawConstruct(MountedTurret m) {
      if (Shaders.blockbuild == null) return;
      TextureRegion icon = this.fullIcon;
      float p = Math.max(m.build, 0.0001F);
      Draw.draw(Layer.blockBuilding, () -> {
         Draw.color(Pal.accent, Pal.remove, 0.0F);
         Shaders.blockbuild.region = icon;
         Shaders.blockbuild.time = Time.time;
         Shaders.blockbuild.alpha = 1.0F;
         Shaders.blockbuild.progress = p;
         Draw.shader(Shaders.blockbuild);
         Draw.rect(icon, m.x, m.y, m.rotation - 90.0F);
         Draw.flush();
         Draw.shader();
         Draw.color();
      });
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      // outline the blocks the turret would stand on
      Seq<mindustry.gen.Building> hosts = TurretMounts.hostsAt(x, y);
      for (mindustry.gen.Building h : hosts) {
         Drawf.selected(h, Tmp.c1.set(valid ? Pal.accent : Pal.remove).a(Mathf.absin(4.0F, 1.0F)));
      }
   }

   /** Draws a mounted turret. `alpha` fades it in while it is being built. */
   public void drawMount(MountedTurret m, float alpha) {
      float rot = m.rotation - 90.0F;
      Draw.color(1.0F, 1.0F, 1.0F, alpha);

      // the platform always, over the blocks the turret stands on (ground units still walk over it)
      Draw.z(Layer.turret - 1.0F);
      Draw.rect(this.baseRegion, m.x, m.y);

      Draw.z(Layer.turret - 0.5F);
      Drawf.shadow(this.bodyRegion, m.x - 1.5F, m.y - 1.5F, rot);

      Draw.z(Layer.turret);
      Draw.color(1.0F, 1.0F, 1.0F, alpha);
      // sprite layer order, bottom to top: gun2, gun1, gun3, wing2, wing1, body
      int[] order = {1, 0, 2};
      for (int i : order) {
         Tmp.v1.trns(m.rotation, -m.recoil[i] * this.barrelRecoil);
         float gx = m.x + Tmp.v1.x, gy = m.y + Tmp.v1.y;
         Draw.rect(this.gunRegions[i], gx, gy, rot);
         if (m.heat > 0.001F) {
            // hot barrels glow red, a little flicker
            Draw.blend(Blending.additive);
            Draw.color(1.0F, 0.3F, 0.15F, m.heat * alpha * (0.55F + Mathf.absin(Time.time, 5.0F, 0.15F)));
            Draw.rect(this.gunRegions[i], gx, gy, rot);
            Draw.blend();
            Draw.color(1.0F, 1.0F, 1.0F, alpha);
         }
      }
      for (int w = 1; w >= 0; w--) {
         float px = WING_PIVOT[w][0], py = WING_PIVOT[w][1];
         // hinge position in the world
         Tmp.v1.set((px - 64.0F) / 4.0F, (64.0F - py) / 4.0F).rotate(rot);
         float swing = (w == 0 ? WING_ANGLE : -WING_ANGLE) * m.wing;
         TextureRegion r = this.wingRegions[w];
         // Draw.rect takes the sprite centre and turns it around (bottom-left + origin), i.e. around the hinge:
         // the centre goes where it must be so that the hinge lands on its place in the turned turret
         float hx = m.x + Tmp.v1.x, hy = m.y + Tmp.v1.y;
         float lx = (px - 64.0F) / 4.0F, ly = (64.0F - py) / 4.0F;
         Draw.rect(r, hx - lx, hy - ly, 32.0F, 32.0F, px / 4.0F, (128.0F - py) / 4.0F, rot + swing);
      }
      Draw.rect(this.bodyRegion, m.x, m.y, rot);
      Draw.reset();
   }

   /**
    * Two uses:
    * <ul>
    *    <li>the "seat" of a mounted turret ({@link #mount} set): never placed on a tile, it only carries the vanilla
    *    turret control unit (BlockUnit) a player takes over to sit in the turret;</li>
    *    <li>a turret built the vanilla way (schematic on bare ground, editor): it turns into a mounted one.</li>
    * </ul>
    */
   public class MinigunBuild extends ItemTurretBuild {
      public MountedTurret mount;

      @Override
      public boolean isValid() {
         return this.mount != null ? !this.mount.removed && this.mount.build >= 1.0F : super.isValid();
      }

      @Override
      public boolean dead() {
         return this.mount != null ? this.mount.removed : super.dead();
      }

      @Override
      public void kill() {
         if (this.mount != null) this.mount.destroy();
         else super.kill();
      }

      @Override
      public void damage(float amount) {
         if (this.mount != null) this.mount.damage(amount);
         else super.damage(amount);
      }

      @Override
      public void updateTile() {
         if (this.mount != null || this.tile == null || this.tile.build != this) return;
         int cx = this.tile.x, cy = this.tile.y;
         mindustry.game.Team t = this.team;
         // the block's placement rotation (the turret's own float `rotation` hides it)
         int rot = ((mindustry.gen.Building)this).rotation;

         mindustry.world.Tile tl = this.tile;
         Core.app.post(() -> {
            if (tl.build == this) {
               tl.setAir();
               MountedTurret m = TurretMounts.spawn(MinigunTurret.this, t, cx, cy, 1.0F);
               m.rotation = rot * 90.0F;
            }
         });
         // stop updating until the post runs
         this.enabled = false;
      }

      @Override
      public void draw() {
         Draw.rect(MinigunTurret.this.region, this.x, this.y);
      }

      // the seat's tile is the turret's centre, where a block under the turret may stand: the name and icon must not
      // be looked up through the tile (that gave the panel the name of the block under it)
      @Override
      public String getDisplayName() {
         return MinigunTurret.this.localizedName;
      }

      @Override
      public TextureRegion getDisplayIcon() {
         return MinigunTurret.this.uiIcon;
      }

      /** a mounted turret's panel: the turret, and under it the panel of the hovered block the turret stands on */
      @Override
      public void display(arc.scene.ui.layout.Table table) {
         super.display(table);
         if (this.mount == null) return;
         mindustry.gen.Building[] shown = {null};
         table.row();
         table.table(t -> {
            t.left();
            Runnable rebuild = () -> {
               t.clearChildren();
               mindustry.gen.Building u = TurretMounts.hoverUnder;
               shown[0] = u;
               if (u == null || !u.isValid()) return;
               t.image().color(mindustry.graphics.Pal.gray).height(3.0F).growX().padTop(6.0F).padBottom(6.0F).row();
               t.table(inner -> {
                  inner.left();
                  u.display(inner);
               }).growX().left();
            };
            rebuild.run();
            t.update(() -> {
               if (TurretMounts.hoverUnder != shown[0]) rebuild.run();
            });
         }).growX().left();
      }
   }

}


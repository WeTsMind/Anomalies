package anomalies;

import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Posc;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * A minigun standing in the world. It is not a tile block: it floats over its 3x3 footprint, on top of whatever blocks
 * are there ("hosts"). The empty cells of the footprint get hidden {@link MountPart} tiles that take hits, ammo and
 * the deconstruct order for it. Hits on the hosts stay with the hosts.
 */
public class MountedTurret {
   public final MinigunTurret type;
   public final Team team;
   /** centre tile */
   public final int tx, ty;
   public final float x, y;

   public float rotation = 90.0F, health;
   /** 0..1 while it is being built; the turret does nothing until 1 */
   public float build = 1.0F;
   /** ammo stock, the last entry is fired first (like vanilla turrets) */
   public final Seq<ItemStack> ammo = new Seq<>();
   public int totalAmmo;

   public float reloadCounter, wing, heat, fireTime, hitTime;
   public final float[] recoil = new float[3];
   public int barrel;

   public Teamc target;
   public final Seq<Building> hosts = new Seq<>();
   float retarget, partTimer, absorbTimer;
   boolean removed;

   public MountedTurret(MinigunTurret type, Team team, int tx, int ty) {
      this.type = type;
      this.team = team;
      this.tx = tx;
      this.ty = ty;
      this.x = tx * Vars.tilesize + type.offset;
      this.y = ty * Vars.tilesize + type.offset;
      this.health = type.mountHealth;
   }

   public float maxHealth() {
      return this.type.mountHealth;
   }

   public int pos() {
      return arc.math.geom.Point2.pack(this.tx, this.ty);
   }

   /** footprint cells, offsets -1..1 for the 3x3 turret */
   public boolean covers(int x, int y) {
      return Math.abs(x - this.tx) <= 1 && Math.abs(y - this.ty) <= 1;
   }

   public void update() {
      if (this.removed) return;
      this.hitTime = Math.max(this.hitTime - Time.delta / 9.0F, 0.0F);

      if ((this.partTimer += Time.delta) >= 30.0F || this.hosts.isEmpty() && this.partTimer >= 5.0F) {
         this.partTimer = 0.0F;
         this.refresh();
      }

      if (this.build < 1.0F) {
         this.build = Math.min(1.0F, this.build + Time.delta / this.type.buildTime);
         return;
      }

      if ((this.absorbTimer += Time.delta) >= 6.0F) {
         this.absorbTimer = 0.0F;
         this.absorb();
      }

      // target
      if (this.target != null && Units.invalidateTarget((Posc)this.target, this.team, this.x, this.y, this.type.range)) {
         this.target = null;
      }
      if ((this.retarget += Time.delta) >= 20.0F) {
         this.retarget = 0.0F;
         if (this.target == null) {
            this.target = Units.closestTarget(this.team, this.x, this.y, this.type.range, u -> u.checkTarget(true, true), b -> true);
         }
      }

      boolean shooting = false;
      if (this.target != null) {
         float aim = Angles.angle(this.x, this.y, this.target.getX(), this.target.getY());
         this.rotation = Angles.moveToward(this.rotation, aim, this.type.rotateSpeed * Time.delta);
         shooting = this.totalAmmo > 0 && Angles.within(this.rotation, aim, 12.0F);
      }

      this.wing = Mathf.approachDelta(this.wing, shooting ? 1.0F : 0.0F, 0.06F);
      for (int i = 0; i < 3; i++) this.recoil[i] = Mathf.approachDelta(this.recoil[i], 0.0F, 0.07F);

      if (shooting) {
         this.fireTime += Time.delta;
         this.reloadCounter += Time.delta;
         if (this.reloadCounter >= this.type.reload) {
            this.reloadCounter %= this.type.reload;
            this.shoot();
         }
      } else {
         // a pause lets the barrels cool down
         this.fireTime = Math.max(0.0F, this.fireTime - Time.delta * 3.0F);
         this.reloadCounter = Math.min(this.reloadCounter + Time.delta, this.type.reload);
      }
      this.heat = Mathf.approachDelta(this.heat, this.fireTime >= this.type.heatDelay ? 1.0F : 0.0F,
            this.fireTime >= this.type.heatDelay ? 1.0F / 180.0F : 1.0F / 240.0F);
   }

   void shoot() {
      ItemStack entry = this.ammo.peek();
      BulletType bullet = this.type.ammoTypes.get(entry.item);
      if (bullet == null) {
         this.ammo.pop();
         return;
      }
      int i = this.barrel;
      Tmp.v1.trns(this.rotation - 90.0F, MinigunTurret.GUN_X[i], MinigunTurret.GUN_Y);
      float bx = this.x + Tmp.v1.x, by = this.y + Tmp.v1.y;
      bullet.create(null, this.team, bx, by, this.rotation + Mathf.range(this.type.inaccuracy));
      bullet.shootEffect.at(bx, by, this.rotation);
      bullet.smokeEffect.at(bx, by, this.rotation);
      this.type.shootSound.at(bx, by, Mathf.random(0.9F, 1.1F));

      this.recoil[i] = 1.0F;
      this.barrel = (i + 1) % 3;

      entry.amount--;
      this.totalAmmo--;
      if (entry.amount <= 0) this.ammo.pop();
   }

   public boolean acceptAmmo(Item item) {
      BulletType b = this.type.ammoTypes.get(item);
      return this.build >= 1.0F && b != null && this.totalAmmo + b.ammoMultiplier <= this.type.maxAmmo;
   }

   public void addAmmo(Item item) {
      BulletType b = this.type.ammoTypes.get(item);
      if (b == null) return;
      int add = (int)b.ammoMultiplier;
      this.totalAmmo += add;
      ItemStack found = null;
      for (ItemStack s : this.ammo) {
         if (s.item == item) { found = s; break; }
      }
      if (found != null) {
         found.amount += add;
         this.ammo.remove(found, true);
         this.ammo.add(found);
      } else {
         this.ammo.add(new ItemStack(item, add));
      }
   }

   /** recounts the hosts and puts phantom parts on the empty cells */
   public void refresh() {
      this.hosts.clear();
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(this.tx + dx, this.ty + dy);
            if (t == null) continue;
            Building b = t.build;
            if (b instanceof MountPart.MountPartBuild) {
               ((MountPart.MountPartBuild)b).attach(this);
               continue;
            }
            if (b != null) {
               if (!this.hosts.contains(b, true)) this.hosts.add(b);
               continue;
            }
            // an empty cell: the turret's own phantom part goes there
            if (Build.validPlace(TurretMounts.part, this.team, t.x, t.y, 0, false)) {
               t.setBlock(TurretMounts.part, this.team, 0);
               if (t.build instanceof MountPart.MountPartBuild) ((MountPart.MountPartBuild)t.build).attach(this);
            }
         }
      }
   }

   /** pulls ammo out of the blocks under it and out of the conveyors and ducts that feed those blocks */
   void absorb() {
      for (Building h : this.hosts) {
         if (!h.isValid() || h instanceof CoreBlock.CoreBuild) continue;
         if (h.items != null && !(h instanceof MultiPart.PartBuild)) {
            for (Item item : this.type.ammoTypes.keys()) {
               while (h.items.has(item) && this.acceptAmmo(item)) {
                  h.items.remove(item, 1);
                  this.addAmmo(item);
               }
            }
         }
         // a conveyor or duct pointing into a block that is completely under the turret still feeds the turret
         for (Building f : h.proximity) {
            if (f.items == null || !f.block.rotate || f.front() != h || this.covers(f.tile.x, f.tile.y)) continue;
            for (Item item : this.type.ammoTypes.keys()) {
               if (f.items.has(item) && this.acceptAmmo(item) && f.removeStack(item, 1) > 0) {
                  this.addAmmo(item);
               }
            }
         }
      }
   }

   public void damage(float amount) {
      if (this.removed) return;
      this.health -= amount;
      this.hitTime = 1.0F;
      if (this.health <= 0.0F) this.destroy();
   }

   public void heal(float amount) {
      this.health = Math.min(this.health + amount, this.maxHealth());
   }

   /** shot down */
   public void destroy() {
      Fx.blockExplosionSmoke.at(this.x, this.y);
      Fx.dynamicExplosion.at(this.x, this.y, this.type.size / 2.0F);
      mindustry.gen.Sounds.blockExplode1.at(this.x, this.y);
      this.remove();
   }

   /** taken apart by a builder: refunds like a deconstructed block */
   public void deconstruct() {
      CoreBlock.CoreBuild core = this.team.core();
      if (core != null && !Vars.state.rules.infiniteResources && !this.team.rules().infiniteResources) {
         float mult = Vars.state.rules.deconstructRefundMultiplier * Mathf.clamp(this.build);
         for (ItemStack s : this.type.requirements) {
            int give = Math.min(Math.round(s.amount * mult), core.storageCapacity - core.items.get(s.item));
            if (give > 0) core.items.add(s.item, give);
         }
      }
      Fx.breakBlock.at(this.x, this.y, this.type.size);
      this.remove();
   }

   public void remove() {
      if (this.removed) return;
      this.removed = true;
      TurretMounts.mounts.remove(this, true);
      // its phantom parts go too
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(this.tx + dx, this.ty + dy);
            if (t != null && t.build instanceof MountPart.MountPartBuild) t.setAir();
         }
      }
   }

   public void draw() {
      if (this.removed) return;
      this.type.drawMount(this, Mathf.clamp(this.build));
   }

   public void write(Writes w) {
      w.i(this.tx);
      w.i(this.ty);
      w.b(this.team.id);
      w.f(this.rotation);
      w.f(this.health);
      w.f(this.build);
      w.s(this.ammo.size);
      for (ItemStack s : this.ammo) {
         w.s(s.item.id);
         w.i(s.amount);
      }
   }

   public static MountedTurret read(Reads r, MinigunTurret type) {
      int tx = r.i(), ty = r.i();
      Team team = Team.get(r.b());
      MountedTurret m = new MountedTurret(type, team, tx, ty);
      m.rotation = r.f();
      m.health = r.f();
      m.build = r.f();
      int n = r.s();
      for (int i = 0; i < n; i++) {
         Item item = Vars.content.item(r.s());
         int amount = r.i();
         if (item != null && amount > 0) {
            m.ammo.add(new ItemStack(item, amount));
            m.totalAmmo += amount;
         }
      }
      return m;
   }
}

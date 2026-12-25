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
   /** items already taken from the core for the construction, per requirement */
   public int[] taken;
   /** ammo stock, the last entry is fired first (like vanilla turrets) */
   public final Seq<ItemStack> ammo = new Seq<>();
   public int totalAmmo;

   public float reloadCounter, wing, heat, fireTime, hitTime;
   /** how far the rate of fire has worked up: 0 just started, 1 full */
   public float spin;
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
      this.taken = new int[type.requirements.length];
   }

   /**
    * One builder's work for one tick, like a vanilla construction site: progress grows with the builder's speed, and
    * the items are taken from the core bit by bit as it grows. Without the items it waits.
    * @return true when the turret is finished
    */
   public boolean construct(mindustry.gen.Unit builder) {
      if (this.build >= 1.0F) return true;
      float step = Time.delta * builder.type.buildSpeed * builder.buildSpeedMultiplier()
            * Vars.state.rules.buildSpeed(this.team)
            / Math.max(this.type.buildTime * Vars.state.rules.buildCostMultiplier, 1.0F);
      boolean free = Vars.state.rules.infiniteResources || this.team.rules().infiniteResources;
      // sandbox (free resources): built at once
      if (free) step = 1.0F;
      float next = Math.min(1.0F, this.build + step);

      if (!free) {
         CoreBlock.CoreBuild core = this.team.core();
         if (core == null) return false;
         float mult = Vars.state.rules.buildCostMultiplier;
         ItemStack[] req = this.type.requirements;
         // first check that the core has everything this step needs, then take it
         for (int i = 0; i < req.length; i++) {
            int want = Math.round(req[i].amount * mult * next) - this.taken[i];
            if (want > 0 && !core.items.has(req[i].item, want)) return false;
         }
         for (int i = 0; i < req.length; i++) {
            int want = Math.round(req[i].amount * mult * next) - this.taken[i];
            if (want > 0) {
               core.items.remove(req[i].item, want);
               this.taken[i] += want;
            }
         }
      }
      this.build = next;
      return this.build >= 1.0F;
   }

   public float maxHealth() {
      return this.type.mountHealth;
   }

   /** the seat a player takes over to sit in the turret (the vanilla turret control unit) */
   MinigunTurret.MinigunBuild seat;

   public MinigunTurret.MinigunBuild seat() {
      if (this.seat == null) {
         // create() gives it the modules (items ...) the info panel reads
         MinigunTurret.MinigunBuild s = (MinigunTurret.MinigunBuild)this.type.newBuilding().create(this.type, this.team);
         s.mount = this;
         s.tile = Vars.world.tile(this.tx, this.ty);
         s.rotation = 0;
         s.set(this.x, this.y);
         this.seat = s;
      }
      this.seat.health = this.health;
      return this.seat;
   }

   /** the control unit of the seat (it follows the turret) */
   public mindustry.gen.Unit seatUnit() {
      if (this.seat == null) return null;
      return this.seat.unit();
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

      // still being built: builders move it on (TurretMounts), it does nothing itself
      if (this.build < 1.0F) return;

      this.updateProjectors();
      // overdrive speeds up turning, reloading, the wings and the barrels' heat, like Building.delta() for a block
      float d = Time.delta * this.timeScale;

      if ((this.absorbTimer += Time.delta) >= 6.0F) {
         this.absorbTimer = 0.0F;
         this.absorb();
      }

      boolean shooting = false;
      mindustry.gen.Unit pilot = this.seatUnit();
      if (pilot != null && pilot.isPlayer()) {
         // a player sits in it: turns to the cursor and fires while the player holds fire
         this.target = null;
         pilot.set(this.x, this.y);
         pilot.rotation(this.rotation);
         pilot.health(this.health);
         float aim = Angles.angle(this.x, this.y, pilot.aimX(), pilot.aimY());
         // without ammo it does not turn at all
         if (this.totalAmmo > 0) {
            this.rotation = Angles.moveToward(this.rotation, aim, this.type.rotateSpeed * d);
         }
         shooting = pilot.isShooting() && this.totalAmmo > 0 && Angles.within(this.rotation, aim, 12.0F);
      } else {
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
      }

      if (this.target != null && this.totalAmmo > 0) {
         float aim = Angles.angle(this.x, this.y, this.target.getX(), this.target.getY());
         this.rotation = Angles.moveToward(this.rotation, aim, this.type.rotateSpeed * d);
         shooting = this.totalAmmo > 0 && Angles.within(this.rotation, aim, 12.0F);
      }

      // a short spin-up (about 0.3 s) when it wants to fire; it fires only once it is done (the sprite has no wings now)
      this.wing = Mathf.approach(this.wing, shooting ? 1.0F : 0.0F, 0.06F * d);
      shooting = shooting && this.wing >= 0.999F;
      for (int i = 0; i < 3; i++) this.recoil[i] = Mathf.approach(this.recoil[i], 0.0F, 0.07F * d);

      if (shooting) {
         this.fireTime += Time.delta;
         this.spin = Mathf.approach(this.spin, 1.0F, d / this.type.spinUp);
         this.reloadCounter += d * Mathf.lerp(this.type.startRate, 1.0F, this.spin);
         if (this.reloadCounter >= this.type.reload) {
            this.reloadCounter %= this.type.reload;
            this.shoot();
         }
      } else {
         // a pause lets the barrels cool down and the rate of fire drop
         this.spin = Mathf.approach(this.spin, 0.0F, d / this.type.spinDown);
         this.fireTime = Math.max(0.0F, this.fireTime - Time.delta * 3.0F);
         this.reloadCounter = Math.min(this.reloadCounter + d, this.type.reload);
      }
      this.heat = Mathf.approachDelta(this.heat, this.fireTime >= this.type.heatDelay ? 1.0F : 0.0F,
            this.fireTime >= this.type.heatDelay ? 1.0F / 180.0F : 1.0F / 240.0F);
      this.syncSeat();
   }

   static java.lang.reflect.Constructor<?> entryCtor;
   final arc.struct.ObjectMap<Item, mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry> entries = new arc.struct.ObjectMap<>();

   /** a vanilla ItemTurret ammo entry (its constructor is not public) */
   mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry entry(Item item) {
      mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry e = this.entries.get(item);
      if (e != null) return e;
      try {
         if (entryCtor == null) {
            entryCtor = mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry.class.getDeclaredConstructor(
                  mindustry.world.blocks.defense.turrets.ItemTurret.class, Item.class, int.class);
            entryCtor.setAccessible(true);
         }
         e = (mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry)entryCtor.newInstance(this.type, item, 0);
      } catch (Throwable t) {
         return null;
      }
      this.entries.put(item, e);
      return e;
   }

   /**
    * The seat is a real (vanilla) turret building of this type: hovering the turret shows it, so the info panel is the
    * normal turret one - health, ammo bar with the ammo kinds, heat. Keep it up to date with the turret.
    */
   public void syncSeat() {
      MinigunTurret.MinigunBuild s = this.seat();
      s.maxHealth = this.maxHealth();
      s.health = this.health;
      s.rotation = this.rotation;
      s.heat = this.heat;
      s.totalAmmo = this.totalAmmo;
      s.ammo.clear();
      for (ItemStack st : this.ammo) {
         mindustry.world.blocks.defense.turrets.ItemTurret.ItemEntry e = this.entry(st.item);
         if (e == null) continue;
         e.amount = st.amount;
         s.ammo.add(e);
      }
   }

   void shoot() {
      ItemStack entry = this.ammo.peek();
      BulletType bullet = this.type.ammoTypes.get(entry.item);
      if (bullet == null) {
         this.ammo.pop();
         return;
      }
      int i = this.barrel;
      Tmp.v1.trns(this.rotation - 90.0F, MinigunTurret.GUN_X[i], MinigunTurret.GUN_Y[i]);
      float bx = this.x + Tmp.v1.x, by = this.y + Tmp.v1.y;
      bullet.create(null, this.team, bx, by, this.rotation + Mathf.range(this.type.inaccuracy));
      bullet.shootEffect.at(bx, by, this.rotation);
      bullet.smokeEffect.at(bx, by, this.rotation);
      // a heavy boom with a sharp crack on top
      this.type.shootSound.at(bx, by, Mathf.random(1.15F, 1.3F), 0.9F);
      mindustry.gen.Sounds.shootDuo.at(bx, by, Mathf.random(0.85F, 0.95F), 1.0F);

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

   /**
    * Ammo comes from everything brought up to the turret: the blocks under it (a crafter making ammo, a container),
    * and any source next to the footprint - conveyors and ducts pointing into it, the end of a bridge, routers,
    * drills and crafters putting out ammo, mass drivers, unloaders next to a storage, and conveyors feeding a sorter or
    * overflow gate that stands next to it. (Conveyors pointing at an empty cell of the footprint feed it directly.)
    */
   void absorb() {
      // the blocks under the turret (a conveyor or a router under it, a crafter making ammo, a container ...)
      sources.clear();
      for (Building h : this.hosts) {
         Building b = real(h);
         if (b != null && !sources.contains(b, true)) sources.add(b);
      }
      for (Building b : sources) this.pullFrom(b, true, true);
      // nothing is fed into the turret from outside: it only takes from the blocks it stands on
   }

   static final Seq<Building> sources = new Seq<>();

   /** a phantom tile of a non-square block stands for that block (it shares its stock) */
   static Building real(Building b) {
      if (b instanceof MultiPart.PartBuild) {
         Building h = ((MultiPart.PartBuild)b).host();
         return h != null && h.isValid() ? h : null;
      }
      return b != null && b.isValid() ? b : null;
   }

   /** is this building under the turret (a host or a phantom part), by its tiles, not by the cached list */
   boolean isMine(Building b) {
      if (b == null) return false;
      if (b instanceof MountPart.MountPartBuild) return ((MountPart.MountPartBuild)b).mount() == this;
      if (this.covers(b.tile.x, b.tile.y)) return true;
      Building r = real(b);
      return r != null && r != b && this.covers(r.tile.x, r.tile.y);
   }

   /**
    * takes ammo out of a source; `hop` = may also look one block further back (through sorters and gates),
    * `under` = the block stands under the turret (then a conveyor gives up whatever it carries, wherever it points)
    */
   void pullFrom(Building b, boolean hop, boolean under) {
      mindustry.world.Block block = b.block;
      if (b instanceof CoreBlock.CoreBuild || b instanceof MountPart.MountPartBuild) return;
      if (block instanceof mindustry.world.blocks.defense.turrets.Turret) return;

      // unloader: it has no stock of its own, it takes straight from the storage next to it
      if (b instanceof mindustry.world.blocks.storage.Unloader.UnloaderBuild) {
         Item only = ((mindustry.world.blocks.storage.Unloader.UnloaderBuild)b).sortItem;
         for (Building s : b.proximity) {
            if (s.items == null || this.isMine(s) || !s.canUnload() || !s.block.unloadable) continue;
            for (Item item : this.type.ammoTypes.keys()) {
               if ((only == null || only == item) && s.items.has(item) && this.acceptAmmo(item)) {
                  s.items.remove(item, 1);
                  this.addAmmo(item);
               }
            }
         }
         return;
      }

      // sorters, overflow gates, junctions keep nothing: the conveyors feeding them are the sources
      boolean passThrough = block instanceof mindustry.world.blocks.distribution.Sorter
            || block instanceof mindustry.world.blocks.distribution.OverflowGate
            || block instanceof mindustry.world.blocks.distribution.Junction;
      if (passThrough) {
         if (!hop) return;
         for (Building f : b.proximity) {
            if (f != null && f.team == this.team && f.block.rotate && f.front() == b && !this.isMine(f)) this.pullFrom(f, false, false);
         }
         return;
      }

      if (b.items == null) return;
      // conveyors and ducts next to the turret only when they point into it
      if (!under && block.rotate && !this.isMine(b.front())) return;
      // a bridge that passes its items on to another bridge is not an end
      if (b instanceof mindustry.world.blocks.distribution.ItemBridge.ItemBridgeBuild
            && block instanceof mindustry.world.blocks.distribution.ItemBridge) {
         mindustry.world.blocks.distribution.ItemBridge ib = (mindustry.world.blocks.distribution.ItemBridge)block;
         int link = ((mindustry.world.blocks.distribution.ItemBridge.ItemBridgeBuild)b).link;
         if (ib.linkValid(b.tile, Vars.world.tile(link))) return;
      }
      for (Item item : this.type.ammoTypes.keys()) {
         // never take what a block needs for its own work
         if (block.consumesItem(item)) continue;
         // several at a time, so a fast belt or a full block is not held up
         for (int n = 0; n < 10 && b.items.has(item) && this.acceptAmmo(item); n++) {
            if (b.removeStack(item, 1) <= 0) break;
            this.addAmmo(item);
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

   /** mend and overdrive projectors of the team near the turret (found again every second) */
   final Seq<Building> projectors = new Seq<>();
   /** each mend projector's charge seen last tick: it drops to 0 on the tick the projector sends its heal pulse */
   final arc.struct.IntFloatMap mendCharge = new arc.struct.IntFloatMap();
   float projectorTimer = 60.0F;
   /** speed multiplier from overdrive projectors, 1 without them */
   public float timeScale = 1.0F;

   /**
    * The turret is not a block, so projectors do not see it on their own: here it takes their effect itself.
    * A mend projector heals it on each pulse by the projector's percent of the turret's health (as it heals blocks),
    * an overdrive projector speeds it up by its boost while it covers the turret.
    */
   void updateProjectors() {
      if ((this.projectorTimer += Time.delta) >= 60.0F) {
         this.projectorTimer = 0.0F;
         this.projectors.clear();
         Vars.indexer.eachBlock(this.team, this.x, this.y, 40.0F * Vars.tilesize,
               b -> b instanceof mindustry.world.blocks.defense.MendProjector.MendBuild
                     || b instanceof mindustry.world.blocks.defense.OverdriveProjector.OverdriveBuild,
               this.projectors::add);
      }

      float half = this.type.size * Vars.tilesize / 2.0F;
      float boost = 1.0F;
      for (Building b : this.projectors) {
         if (!b.isValid() || b.team != this.team) continue;
         if (b instanceof mindustry.world.blocks.defense.MendProjector.MendBuild) {
            mindustry.world.blocks.defense.MendProjector.MendBuild mb = (mindustry.world.blocks.defense.MendProjector.MendBuild)b;
            mindustry.world.blocks.defense.MendProjector mp = (mindustry.world.blocks.defense.MendProjector)b.block;
            float last = this.mendCharge.get(b.id, mb.charge);
            this.mendCharge.put(b.id, mb.charge);
            if (mb.charge < last && mb.efficiency > 0.0F && this.health < this.maxHealth() && b.within(this.x, this.y, mb.range() + half)) {
               this.heal(this.maxHealth() * (mp.healPercent + mb.phaseHeat * mp.phaseBoost) / 100.0F * mb.efficiency);
               Fx.healBlockFull.at(this.x, this.y, this.type.size, mp.baseColor, this.type);
            }
         } else {
            mindustry.world.blocks.defense.OverdriveProjector.OverdriveBuild ob = (mindustry.world.blocks.defense.OverdriveProjector.OverdriveBuild)b;
            if (ob.efficiency > 0.0F && b.within(this.x, this.y, ob.range() + half)) {
               boost = Math.max(boost, ob.realBoost());
            }
         }
      }
      this.timeScale = boost;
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
         float mult = Vars.state.rules.deconstructRefundMultiplier;
         ItemStack[] req = this.type.requirements;
         for (int i = 0; i < req.length; i++) {
            // what was really spent on it (an unfinished one gives back only part)
            int give = Math.min(Math.round(this.taken[i] * mult), core.storageCapacity - core.items.get(req[i].item));
            if (give > 0) core.items.add(req[i].item, give);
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
      if (this.build < 1.0F) this.type.drawConstruct(this);
      else this.type.drawMount(this, 1.0F);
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
      w.b(this.taken.length);
      for (int t : this.taken) w.i(t);
   }

   public static MountedTurret read(Reads r, MinigunTurret type, int version) {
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
      // saves from before the step-by-step construction have no record of the spent items
      int tn = version >= 2 ? r.b() : 0;
      if (version < 2) {
         for (int i = 0; i < m.taken.length; i++) m.taken[i] = Math.round(type.requirements[i].amount * m.build);
      }
      for (int i = 0; i < tn; i++) {
         int v = r.i();
         if (i < m.taken.length) m.taken[i] = v;
      }
      return m;
   }
}

package anomalies;

import arc.graphics.g2d.Draw;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.gen.Unit;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * A wall that carries one {@link ModuleBlock} of its size. The module is placed from the build menu onto the wall (see
 * {@link WallModules}); the wall keeps it: its construction progress, the items spent on it, drawing and saving.
 */
public class ModularWall extends Wall {
   public ModularWall(String name) {
      super(name);
      this.buildType = () -> new ModularWallBuild();
      // modules may work every tick (the shield module)
      this.update = true;
   }

   @Override
   public void init() {
      super.init();
      // walls are drawn into the static block cache and their draw() is skipped (drawDynamic = false); the module on top
      // is drawn in draw(), so it must be called every frame. The wall itself still comes from the cache.
      this.drawDynamic = true;
   }

   public class ModularWallBuild extends WallBuild {
      /** module on the wall (finished or being built), or null */
      public ModuleBlock module;
      /** 0..1 while the module is being built; it works only at 1 */
      public float moduleBuild;
      /** items already taken from the core for the module, per requirement */
      public int[] taken = new int[0];
      /** working state of the module (saved): its own health (-1 = not set up yet), a cooldown in ticks, a hit flash 0..1 */
      public float modHealth = -1F, modCooldown, modHit;

      public boolean hasModule() {
         return this.module != null && this.moduleBuild >= 1F;
      }

      /** starts a module construction site on the wall */
      public void startModule(ModuleBlock m) {
         this.module = m;
         this.moduleBuild = 0F;
         this.taken = new int[m.requirements.length];
         this.resetModuleState();
      }

      void resetModuleState() {
         this.modHealth = -1F;
         this.modCooldown = 0F;
         this.modHit = 0F;
      }

      @Override
      public void updateTile() {
         super.updateTile();
         if (this.hasModule()) this.module.updateWall(this);
      }

      /** the module may take the hit (or part of it) first */
      @Override
      public void damage(float amount) {
         if (this.hasModule()) amount = this.module.absorbDamage(this, amount);
         if (amount > 0F) super.damage(amount);
      }

      /**
       * One builder's work for one tick, like a vanilla construction site: progress grows with the builder's speed and
       * the items are taken from the core bit by bit. Without the items it waits.
       * @return true when the module is finished
       */
      public boolean constructModule(Unit builder) {
         ModuleBlock m = this.module;
         if (m == null) return false;
         if (this.moduleBuild >= 1F) return true;
         float step = Time.delta * builder.type.buildSpeed * builder.buildSpeedMultiplier()
               * Vars.state.rules.buildSpeed(this.team) / Math.max(m.buildTime * Vars.state.rules.buildCostMultiplier, 1F);
         boolean free = Vars.state.rules.infiniteResources || this.team.rules().infiniteResources;
         if (free) step = 1F;
         float next = Math.min(1F, this.moduleBuild + step);
         if (!free) {
            CoreBlock.CoreBuild core = this.team.core();
            if (core == null) return false;
            float mult = Vars.state.rules.buildCostMultiplier;
            ItemStack[] req = m.requirements;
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
         this.moduleBuild = next;
         return this.moduleBuild >= 1F;
      }

      /** takes the module off, refunding what was spent on it like a deconstructed block */
      public void removeModule() {
         ModuleBlock m = this.module;
         if (m == null) return;
         CoreBlock.CoreBuild core = this.team.core();
         if (core != null && !Vars.state.rules.infiniteResources && !this.team.rules().infiniteResources) {
            float mult = Vars.state.rules.deconstructRefundMultiplier;
            for (int i = 0; i < m.requirements.length && i < this.taken.length; i++) {
               ItemStack r = m.requirements[i];
               int give = Math.min(Math.round(this.taken[i] * mult), core.storageCapacity - core.items.get(r.item));
               if (give > 0) core.items.add(r.item, give);
            }
         }
         Fx.breakBlock.at(this.x, this.y, m.size);
         this.module = null;
         this.moduleBuild = 0F;
         this.taken = new int[0];
         this.resetModuleState();
      }

      @Override
      public void draw() {
         super.draw();
         if (this.module == null) return;
         if (this.moduleBuild >= 1F) {
            // just above the cached wall
            float z = Draw.z();
            Draw.z(mindustry.graphics.Layer.block + 0.1F);
            Draw.rect(this.module.region, this.x, this.y);
            Draw.z(z);
            this.module.drawWall(this);
            Draw.z(z);
         } else {
            this.module.drawConstruct(this.x, this.y, this.moduleBuild);
         }
      }

      @Override
      public void onDestroyed() {
         super.onDestroyed();
         if (this.hasModule()) this.module.onWallDestroyed(this);
      }

      @Override
      public byte version() {
         return 3;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.str(this.module == null ? "" : this.module.name);
         write.f(this.moduleBuild);
         write.b(this.taken.length);
         for (int t : this.taken) write.i(t);
         write.f(this.modHealth);
         write.f(this.modCooldown);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision == 1) {
            // the first version installed modules by clicking: one byte, 0 = the explosion module
            int id = read.b();
            if (id == 0 && AnomalyMod.explosionModule != null) {
               this.startModule(AnomalyMod.explosionModule);
               this.moduleBuild = 1F;
               for (int i = 0; i < this.taken.length; i++) this.taken[i] = this.module.requirements[i].amount;
            }
         } else if (revision >= 2) {
            String name = read.str();
            float progress = read.f();
            int n = read.b();
            int[] t = new int[n];
            for (int i = 0; i < n; i++) t[i] = read.i();
            ModuleBlock m = name.isEmpty() ? null : ModuleBlock.byName(name);
            if (m != null) {
               this.startModule(m);
               this.moduleBuild = progress;
               for (int i = 0; i < Math.min(n, this.taken.length); i++) this.taken[i] = t[i];
            }
            if (revision >= 3) {
               float h = read.f(), c = read.f();
               if (m != null) {
                  this.modHealth = h;
                  this.modCooldown = c;
               }
            }
         }
      }
   }
}

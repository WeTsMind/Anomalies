package anomalies;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
import arc.scene.ui.Image;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BuildVisibility;

/**
 * Hidden 1x1 tile under an empty cell of a mounted turret's footprint. It takes the hits (passes them to the turret),
 * takes ammo from conveyors, shows the turret when hovered, and lets the turret be selected for deconstruction.
 */
public class MountPart extends Block {
   public MountPart(String name) {
      super(name);
      this.size = 1;
      this.health = 100;
      this.solid = true;
      this.update = true;
      this.destructible = true;
      // can be picked for deconstruction: the order is taken over by TurretMounts and takes the turret down
      this.breakable = true;
      this.rebuildable = false;
      this.hasItems = false;
      this.buildVisibility = BuildVisibility.hidden;
      this.inEditor = false;
      this.squareSprite = false;
      this.buildType = MountPartBuild::new;
   }

   public class MountPartBuild extends Building {
      /** centre tile of the turret */
      public int link = -1;
      MountedTurret mount;
      float orphan;

      void attach(MountedTurret m) {
         this.mount = m;
         this.link = m.pos();
      }

      MountedTurret mount() {
         if (this.mount == null || this.mount.removed) {
            this.mount = this.link == -1 ? null : TurretMounts.at(this.link);
         }
         return this.mount;
      }

      @Override
      public void updateTile() {
         if (this.mount() == null) {
            // no turret any more: the part goes
            if ((this.orphan += Time.delta) > 60.0F) {
               Tile t = this.tile;
               Core.app.post(() -> { if (t.build == this) t.setAir(); });
            }
         } else {
            this.orphan = 0.0F;
         }
      }

      @Override
      public void draw() {
         // the turret draws itself
      }

      @Override
      public void damage(float amount) {
         MountedTurret m = this.mount();
         if (m != null) m.damage(amount);
      }

      @Override
      public void damage(Team source, float amount) {
         this.damage(amount);
      }

      // mend projectors heal the turret through MountedTurret.updateProjectors (once per pulse, by the turret's own
      // health), not through these parts: here a pulse would count once per empty cell and by the part's health
      @Override
      public boolean damaged() {
         return false;
      }

      @Override
      public void heal(float amount) {
      }

      @Override
      public float healthf() {
         MountedTurret m = this.mount();
         return m == null ? 1.0F : m.health / m.maxHealth();
      }

      @Override
      public boolean canPickup() {
         return false;
      }

      // the turret takes nothing in from outside (conveyors, units): it only draws ammo from the blocks under it
      @Override
      public boolean acceptItem(Building source, Item item) {
         return false;
      }

      @Override
      public int acceptStack(Item item, int amount, mindustry.gen.Teamc source) {
         return 0;
      }

      // hovering a part shows the turret

      @Override
      public String getDisplayName() {
         MountedTurret m = this.mount();
         return m != null ? m.type.localizedName : super.getDisplayName();
      }

      @Override
      public TextureRegion getDisplayIcon() {
         MountedTurret m = this.mount();
         return m != null ? m.type.uiIcon : super.getDisplayIcon();
      }

      @Override
      public void display(Table table) {
         MountedTurret m = this.mount();
         if (m == null) {
            super.display(table);
            return;
         }
         table.table(t -> {
            t.left();
            t.add(new Image(m.type.uiIcon)).size(32.0F);
            t.labelWrap(m.type.localizedName).left().width(190.0F).padLeft(5.0F);
         }).growX().left();
         table.row();
         table.table(bars -> {
            bars.defaults().growX().height(18.0F).pad(4.0F);
            bars.add(new Bar("stat.health", Pal.health, () -> m.health / m.maxHealth())).row();
            bars.add(new Bar("stat.ammo", Pal.ammo, () -> m.totalAmmo / (float)m.type.maxAmmo)).row();
            bars.add(new Bar(() -> Core.bundle.get("bar.heat"), () -> Pal.lightOrange, () -> m.heat)).row();
         }).growX();
      }

      @Override
      public void drawSelect() {
         MountedTurret m = this.mount();
         if (m != null) Drawf.dashCircle(m.x, m.y, m.type.range, this.team.color);
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.i(this.link);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.link = read.i();
      }
   }
}

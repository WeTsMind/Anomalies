package anomalies;

import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Unit;
import mindustry.type.Weapon;

/**
 * The Golden ratio turret: the weapon from the unit's JSON, but its cell (golden-ratio-turret-cell.png) is tinted like the
 * cells of the other units of the mod ({@link TeamTint}: dims to dark grey and pulses when damaged) instead of the plain
 * team colour the game gives a JSON unit.
 */
public class GoldenWeapon extends Weapon {
   public GoldenWeapon() {
      super();
   }

   /** a copy of the given weapon (every field) as a GoldenWeapon */
   public static GoldenWeapon of(Weapon src) throws IllegalAccessException {
      GoldenWeapon w = new GoldenWeapon();
      for (Field f : Weapon.class.getDeclaredFields()) {
         if (Modifier.isStatic(f.getModifiers())) continue;
         f.setAccessible(true);
         f.set(w, f.get(src));
      }
      return w;
   }

   @Override
   public void draw(Unit unit, WeaponMount mount) {
      TextureRegion cell = this.cellRegion;
      // the game draws nothing for a cell region that is not found: the cell is drawn below, with the mod's tint
      this.cellRegion = arc.Core.atlas.find("anomalies-golden-weapon-no-cell");
      try {
         super.draw(unit, mount);
      } finally {
         this.cellRegion = cell;
      }
      if (cell == null || !cell.found()) return;

      // the same placement as the weapon sprite (Weapon.draw)
      float z = Draw.z();
      Draw.z(z + this.layerOffset);
      float rotation = unit.rotation - 90.0F;
      float realRecoil = Mathf.pow(mount.recoil, this.recoilPow) * this.recoil;
      float weaponRotation = rotation + (this.rotate ? mount.rotation : this.baseRotation);
      float wx = unit.x + Angles.trnsx(rotation, this.x, this.y) + Angles.trnsx(weaponRotation, 0.0F, -realRecoil);
      float wy = unit.y + Angles.trnsy(rotation, this.x, this.y) + Angles.trnsy(weaponRotation, 0.0F, -realRecoil);
      Draw.color(TeamTint.cell(unit));
      Draw.rect(cell, wx, wy, cell.width * Draw.scl * Mathf.sign(!this.flipSprite), cell.height * Draw.scl, weaponRotation);
      Draw.color();
      Draw.z(z);
   }
}

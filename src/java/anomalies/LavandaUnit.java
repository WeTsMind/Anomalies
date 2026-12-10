package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import mindustry.content.Fx;
import mindustry.entities.part.HoverPart;
import mindustry.gen.Unit;
import mindustry.gen.ElevationMoveUnit;
import mindustry.graphics.Layer;
import mindustry.type.UnitType;
import mindustry.type.Weapon;

/**
 * Lavanda: a ground hover unit (levitates like the Elude). Sprites share a 128x128 canvas (4 px = 1 world unit), the unit centre is the canvas centre.
 * - lavanda.png the hull, lavanda-mid.png the middle piece drawn over the muzzle root, lavanda-cell.png the cell (team colour,
 *   works like a regular cell), lavanda-gun.png the turret with the muzzle (turns around its base, it recoils when firing; the sprite is padded so that its centre is the pivot);
 * - 3 hover rings per side (same effect as the Elude), at the red dots of the reference picture;
 * - fires violet glowing bullets (60 damage) that break into 3 glowing shards (20 damage each) on a hit.
 */
public class LavandaUnit extends UnitType {
   /** hover ring positions (local units: x to the side, y forward): front, middle, rear */
   static final float[][] HOVER = new float[][]{{3.1F, 7.8F}, {5.3F, 0.4F}, {3.4F, -7.45F}};
   /** turret pivot along the hull axis (world units) */
   static final float PIVOT_Y = -0.25F;
   TextureRegion midRegion, cellRegion;

   public LavandaUnit(String name) {
      super(name);
      this.constructor = ElevationMoveUnit::create; // the same kind of ground hover unit as the Elude
      this.alwaysUnlocked = true;
      this.flying = false;
      this.hovering = true; // levitates over the ground (and over deep water) without drowning
      this.canDrown = false;
      // 200 + 200 bonus of the Fialka branch (the bonus doubles with every tier: +200, +400, +800)
      this.health = 400.0F;
      this.armor = 2.0F;
      this.speed = 1.0F;
      this.hitSize = 14.0F;
      this.rotateSpeed = 5.0F;
      this.faceTarget = false; // the turret turns by itself, the hull keeps facing where it moves
      this.targetAir = true;
      this.targetGround = true;
      this.outlines = false;
      this.drawCell = false;
      this.engineSize = 0.0F;

      // the turret: turns freely around its base (the sprite is padded so that its centre is the pivot), small recoil
      Weapon gun = new Weapon("anomalies-lavanda-gun");
      gun.x = 0.0F;
      gun.y = -0.25F; // the pivot is the centre of the turret (the middle piece)
      gun.shootY = 8.0F;
      gun.mirror = false;
      gun.rotate = true;
      gun.rotateSpeed = 8.0F;
      gun.reload = 40.0F;
      gun.recoil = 2.0F;
      gun.recoilTime = 16.0F;
      gun.shootCone = 8.0F;
      gun.ejectEffect = Fx.none;
      gun.shootSound = ModSounds.lavandaShot();
      gun.bullet = new LavandaShot();
      this.weapons.add(gun);

      // levitation: hover rings on both sides, like the Elude
      for (float[] h : HOVER) {
         final float hx = h[0], hy = h[1];
         this.parts.add(new HoverPart() {{
            x = hx;
            y = hy;
            mirror = true;
            radius = 4.5F;
            phase = 90.0F;
            stroke = 2.0F;
            layerOffset = -0.001F;
            color = Color.valueOf("bf92f9");
         }});
      }
   }

   public void load() {
      super.load();
      this.midRegion = Core.atlas.find(this.name + "-mid");
      this.cellRegion = Core.atlas.find(this.name + "-cell");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   /** no shadow and no dark soft blob under the unit */
   @Override
   public void drawShadow(Unit unit) {
   }

   public void drawSoftShadow(Unit unit) {
   }

   public void drawSoftShadow(float x, float y, float rotation, float alpha) {
   }

   public void draw(Unit unit) {
      float z = UnitZ.of(this, unit); // the body layer: the turret pieces go on it, after the body (see UnitZ)
      float rot = unit.rotation - 90.0F;

      // hull, muzzle (with its recoil) and hover rings
      TurretPatch.shadowOff();
      try {
         super.draw(unit);
      } finally {
         TurretPatch.shadowOn();
      }

      // the turret (middle piece + cell) turns together with the muzzle around the same pivot; the cell is dark when damaged, pulsing, otherwise the team colour
      float tr = rot;
      if (unit.mounts.length > 0) tr = unit.rotation - 90.0F + unit.mounts[0].rotation;
      float tx = unit.x + Mathf.cosDeg(unit.rotation) * PIVOT_Y;
      float ty = unit.y + Mathf.sinDeg(unit.rotation) * PIVOT_Y;
      Draw.z(z);
      Draw.rect(this.midRegion, tx, ty, tr);
      Draw.color(TeamTint.cell(unit));
      Draw.rect(this.cellRegion, tx, ty, tr);
      Draw.reset();
   }
}

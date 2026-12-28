package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.geom.Intersector;
import arc.util.Time;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.entities.units.WeaponMount;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.weapons.RepairBeamWeapon;

/**
 * The repair beam of the core units (Seraph, Ophan) that also burns anomalies: {@link #BURN_TIME} of holding it on an anomaly
 * removes it. It takes the same anomalies as the Anomaly Hunter (no ball lightning, no mirrors of a team).
 * A unit counts once however many beams it has; several units together burn faster. Off the beam the anomaly recovers twice as
 * fast as it burns. A ring at the end of the beam shows the progress.
 *
 * Multiplayer: every side counts the progress (for the ring), only the server removes the anomaly.
 */
public class AnomalyBeam extends RepairBeamWeapon {
   /** ticks of holding the beam on an anomaly: 1 minute */
   public static final float BURN_TIME = 3600.0F;
   static final Map<Anomaly, Burn> burns = new WeakHashMap<>();

   static class Burn {
      float progress, last;
      /** the unit counted last: its second beam in the same tick adds nothing */
      int unit = -1;
   }

   public AnomalyBeam(String name) {
      super(name);
   }

   @Override
   public void update(Unit unit, WeaponMount mount) {
      super.update(unit, mount);
      HealBeamMount beam = (HealBeamMount)mount;
      if (!mount.shoot || !unit.canShoot() || beam.strength < 0.5F) return;
      for (int i = 0; i < AnomalyManager.list.size; ++i) {
         Anomaly a = AnomalyManager.list.get(i);
         if (AnomalyHunter.validTarget(a) && this.touches(unit, beam, a)) burn(unit, a);
      }
   }

   /** the beam passes over the anomaly or ends on it (with a little slack: the drawing is wider than the radius) */
   boolean touches(Unit unit, HealBeamMount beam, Anomaly a) {
      float rot = unit.rotation - 90.0F;
      float sx = unit.x + Angles.trnsx(rot, this.x, this.y), sy = unit.y + Angles.trnsy(rot, this.x, this.y);
      return Intersector.distanceSegmentPoint(sx, sy, beam.lastEnd.x, beam.lastEnd.y, a.x, a.y) <= a.tileRadius * 8.0F + 6.0F;
   }

   static void burn(Unit unit, Anomaly a) {
      Burn b = burns.get(a);
      if (b == null) burns.put(a, b = new Burn());
      float gap = Time.time - b.last;
      if (gap <= 0.0F && b.unit == unit.id) return;
      if (gap > Time.delta * 2.0F) b.progress = Math.max(0.0F, b.progress - (gap - Time.delta) * 2.0F);
      b.progress = Math.min(BURN_TIME, b.progress + Time.delta);
      b.last = Time.time;
      b.unit = unit.id;
      if (b.progress >= BURN_TIME && !Vars.net.client()) {
         AnomalyHunter.burnOut(a);
         burns.remove(a);
      }
   }

   @Override
   public void draw(Unit unit, WeaponMount mount) {
      super.draw(unit, mount);
      HealBeamMount beam = (HealBeamMount)mount;
      // one ring per unit: the mirrored copy of the beam does not draw its own
      if (!mount.shoot || beam.strength < 0.5F || this.x < 0.0F) return;
      for (int i = 0; i < AnomalyManager.list.size; ++i) {
         Anomaly a = AnomalyManager.list.get(i);
         Burn b = burns.get(a);
         if (b == null || Time.time - b.last > 5.0F || !this.touches(unit, beam, a)) continue;
         float z = Draw.z();
         Draw.z(Layer.flyingUnit + 0.2F);
         Lines.stroke(1.6F, Color.black);
         Draw.alpha(0.35F);
         Lines.circle(beam.lastEnd.x, beam.lastEnd.y, 6.0F);
         Lines.stroke(1.2F, this.laserColor);
         Lines.arc(beam.lastEnd.x, beam.lastEnd.y, 6.0F, b.progress / BURN_TIME, 90.0F);
         Draw.reset();
         Draw.z(z);
         return;
      }
   }
}
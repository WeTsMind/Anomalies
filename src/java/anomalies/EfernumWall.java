package anomalies;

import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Bullet;
import mindustry.gen.Call;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.world.blocks.defense.Wall;
import mindustry.world.meta.StatUnit;

/**
 * Efernum wall (efernum_wall.ase): when an enemy unit's shot hits it, there is a chance that the wall throws that unit
 * {@link #pushDistance} away from itself and hurts it, with a green shock.
 */
public class EfernumWall extends Wall {
   public float pushChance = 0.35F;
   /** world units */
   public float pushDistance = 2.0F * Vars.tilesize;
   public float pushDamage = 300.0F;

   /** ticks the throw takes, and ticks after its start during which the same unit is not thrown again */
   static final float PUSH_TIME = 9.0F, PUSH_REST = 30.0F;
   static final Color GREEN = Color.valueOf("7be35f"), PALE = Color.valueOf("dcffc4");

   static final Seq<Push> pushes = new Seq<>();
   static boolean hooked;

   /** at the wall, rotation = toward the unit: a flash and arcs flying off along the throw */
   static final Effect wallShock = new Effect(24.0F, 120.0F, e -> {
      float out = Interp.pow3Out.apply(e.fin());
      Draw.color(PALE, GREEN, e.fin());
      for (int i = 0; i < 3; i++) {
         float r = 7.0F + out * (26.0F - i * 7.0F);
         Lines.stroke((3.2F - i * 0.7F) * e.fout());
         Lines.arc(e.x, e.y, r, 0.22F, e.rotation - 39.6F);
      }
      Draw.alpha(e.fout() * 0.7F);
      Fill.circle(e.x + Angles.trnsx(e.rotation, 7.0F), e.y + Angles.trnsy(e.rotation, 7.0F), 6.0F * e.fout());
   });

   /** where the unit stood, rotation = the way it is thrown: a ring, speed streaks along the throw and sparks */
   static final Effect unitShock = new Effect(26.0F, 120.0F, e -> {
      float out = Interp.pow3Out.apply(e.fin());
      Draw.color(PALE, GREEN, e.fin());
      Lines.stroke(2.4F * e.fout());
      Lines.circle(e.x, e.y, 3.0F + out * 13.0F);
      for (int i = -2; i <= 2; i++) {
         float side = i * 3.4F, start = out * 13.0F - Math.abs(i) * 2.0F;
         float x = e.x + Angles.trnsx(e.rotation, start, side), y = e.y + Angles.trnsy(e.rotation, start, side);
         Lines.stroke((2.2F - Math.abs(i) * 0.5F) * e.fout());
         Lines.lineAngle(x, y, e.rotation, 13.0F * e.fout() + 2.0F);
      }
      Angles.randLenVectors(e.id, 9, 6.0F + out * 24.0F, e.rotation, 38.0F,
            (x, y) -> Fill.square(e.x + x, e.y + y, 1.7F * e.fout(), 45.0F));
   });

   static class Push {
      Unit unit;
      float dx, dy, time;
   }

   public EfernumWall(String name) {
      super(name);
      this.buildType = () -> new EfernumWallBuild();
      if (!hooked) {
         hooked = true;
         Events.run(EventType.Trigger.update, EfernumWall::updatePushes);
         Events.on(EventType.WorldLoadEvent.class, e -> pushes.clear());
      }
   }

   @Override
   public void setStats() {
      super.setStats();
      this.stats.add(new mindustry.world.meta.Stat("anomalies-push-chance", mindustry.world.meta.StatCat.function), this.pushChance * 100.0F, StatUnit.percent);
      this.stats.add(new mindustry.world.meta.Stat("anomalies-push-damage", mindustry.world.meta.StatCat.function), this.pushDamage);
      this.stats.add(new mindustry.world.meta.Stat("anomalies-push-distance", mindustry.world.meta.StatCat.function), this.pushDistance / Vars.tilesize, StatUnit.blocks);
   }

   /** moves the thrown units: fast at first, then slower; walls in the way stop the units that cannot cross them */
   static void updatePushes() {
      if (pushes.isEmpty() || !Vars.state.isGame() || Vars.state.isPaused()) return;
      for (int i = pushes.size - 1; i >= 0; i--) {
         Push p = pushes.get(i);
         float before = Interp.pow2Out.apply(Mathf.clamp(p.time / PUSH_TIME));
         p.time += Time.delta;
         float step = Interp.pow2Out.apply(Mathf.clamp(p.time / PUSH_TIME)) - before;
         if (!p.unit.isValid() || p.time >= PUSH_REST) {
            if (p.unit.isValid() && step > 0.0F) p.unit.move(p.dx * step, p.dy * step);
            pushes.remove(i);
         } else if (step > 0.0F) {
            p.unit.move(p.dx * step, p.dy * step);
         }
      }
   }

   public class EfernumWallBuild extends WallBuild {
      /** every hit that comes from a bullet, laser or explosion of one goes through here */
      @Override
      public void damage(Bullet bullet, Team source, float damage) {
         super.damage(bullet, source, damage);
         // the server decides, the clients get the effect and the unit's new place from it
         if (Vars.net.client() || bullet == null || damage <= 0.0F || !(bullet.owner instanceof Unit)) return;
         Unit u = (Unit) bullet.owner;
         if (u.team == this.team || !u.isValid() || pushes.contains(p -> p.unit == u)) return;
         if (!Mathf.chance(EfernumWall.this.pushChance)) return;
         this.push(u);
      }

      void push(Unit u) {
         float angle = this.angleTo(u);
         Push p = new Push();
         p.unit = u;
         p.dx = Angles.trnsx(angle, EfernumWall.this.pushDistance);
         p.dy = Angles.trnsy(angle, EfernumWall.this.pushDistance);
         pushes.add(p);
         Call.effect(wallShock, this.x, this.y, angle, GREEN);
         Call.effect(unitShock, u.x, u.y, angle, GREEN);
         Call.soundAt(Sounds.shockBullet, u.x, u.y, 0.8F, Mathf.random(0.8F, 1.0F));
         // the full damage, whatever the armour
         u.damagePierce(EfernumWall.this.pushDamage);
      }
   }
}
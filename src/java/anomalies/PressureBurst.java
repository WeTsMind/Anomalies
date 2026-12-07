package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Interp;
import mindustry.entities.Effect;

/**
 * A pressure explosion: a gas tank bursting, not a reactor. No fire ball: a pale shock ring rushes out, jets of grey gas
 * shoot out in every direction and a cloud of gas spreads and thins out.
 */
public final class PressureBurst {
   static final Color GAS = Color.valueOf("7d7071");
   static final Color GAS_LIGHT = Color.valueOf("c9c3c4");

   private PressureBurst() {
   }

   /** the burst for a block that blows up with the given radius in world units */
   public static Effect of(float radius) {
      return new Effect(50.0F, radius * 2.5F, e -> {
         // shock ring: fast at first, then slows down
         float ring = Interp.pow3Out.apply(e.fin());
         Draw.color(Color.white, GAS_LIGHT, e.fin());
         Draw.alpha(e.fout() * 0.9F);
         Lines.stroke(4.0F * e.fout() + 0.5F);
         Lines.circle(e.x, e.y, radius * ring);

         // the jets of gas thrown out
         Draw.color(GAS_LIGHT, GAS, e.fin());
         Draw.alpha(Math.min(1.0F, e.fout() * 1.6F));
         Lines.stroke(2.2F * e.fout());
         Angles.randLenVectors(e.id, 14, radius * 0.95F * Interp.pow2Out.apply(e.fin()), (x, y) ->
            Lines.lineAngle(e.x + x, e.y + y, Angles.angle(x, y), 3.0F + 7.0F * e.fout()));

         // the cloud: puffs that drift out, swell and fade
         Draw.color(GAS, GAS_LIGHT, 0.3F);
         Draw.alpha(0.75F * e.fout());
         Angles.randLenVectors(e.id + 1, 18, radius * 0.75F * Interp.pow3Out.apply(e.fin()), (x, y) ->
            Fill.circle(e.x + x, e.y + y, 2.0F + radius * 0.14F * Interp.pow2Out.apply(e.fin())));
         Draw.reset();
      });
   }
}

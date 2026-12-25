package anomalies;

import arc.graphics.Color;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.entities.Effect;

public class AnomalyFx {
   static final Color tmp = new Color();

   /** rotation is the radius */
   public static final Effect pulse = new Effect(35.0F, 200.0F, e -> {
      float r = e.finpow() * e.rotation + 2.0F;
      tmp.set(e.color).lerp(Color.white, e.fout() * 0.5F);
      AnomalyDraw.glow(e.x, e.y, r * 1.1F, e.color, e.fout() * 0.3F);
      AnomalyDraw.ring(e.x, e.y, r, 0.6F + e.fout() * 2.6F, tmp, e.fout());
   });

   public static final Effect spawn = new Effect(50.0F, 240.0F, e -> {
      float r = e.finpow() * e.rotation * 1.4F;
      tmp.set(e.color).lerp(Color.white, e.fout() * 0.6F);
      AnomalyDraw.glow(e.x, e.y, e.rotation * (0.6F + 0.8F * e.finpow()), e.color, e.fout() * 0.5F);
      AnomalyDraw.glow(e.x, e.y, e.rotation * 0.5F * e.fout(), Color.white, e.fout() * 0.8F);
      AnomalyDraw.ring(e.x, e.y, r, 0.6F + e.fout() * 3.0F, tmp, e.fout());
      AnomalyDraw.ring(e.x, e.y, r * 0.6F, 0.4F + e.fout() * 1.6F, e.color, e.fout() * 0.6F);
      Angles.randLenVectors((long)e.id, 14, e.finpow() * e.rotation * 1.25F, (x, y) ->
         AnomalyDraw.streak(e.x + x, e.y + y, Mathf.angle(x, y), 2.0F + e.fout() * 7.0F, 0.4F + e.fout() * 1.1F, tmp, e.fout()));
   });
}
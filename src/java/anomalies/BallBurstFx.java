package anomalies;

import arc.graphics.Color;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.entities.Effect;

public class BallBurstFx {
   static final Color glow = Color.valueOf("ffd21f");
   static final Color core = Color.valueOf("fff8d0");
   public static final Effect burst = new Effect(45.0F, (e) -> {
      float out = e.fout(), grow = e.finpow();
      AnomalyDraw.glow(e.x, e.y, 10.0F + grow * 24.0F, glow, out * 0.55F);
      AnomalyDraw.glow(e.x, e.y, out * 17.0F, core, out);
      AnomalyDraw.ring(e.x, e.y, 4.0F + grow * 30.0F, 0.5F + out * 3.2F, glow, out);
      AnomalyDraw.ring(e.x, e.y, 2.0F + grow * 15.0F, 0.4F + out * 2.0F, core, out * 0.8F);
      Angles.randLenVectors((long)e.id, 16, 8.0F + grow * 32.0F, (x, y) ->
         AnomalyDraw.streak(e.x + x, e.y + y, Mathf.angle(x, y), out * 11.0F + 1.0F, out * 1.3F + 0.2F, core, out));
      Angles.randLenVectors((long)(e.id + 1), 9, 5.0F + grow * 22.0F, (x, y) ->
         AnomalyDraw.glow(e.x + x, e.y + y, out * 3.6F, glow, out));
   });

   public static void play(float x, float y) {
      burst.at(x, y, 0.0F, glow);
   }
}

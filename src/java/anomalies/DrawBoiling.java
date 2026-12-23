package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Interp;
import arc.math.Mathf;
import mindustry.gen.Building;
import mindustry.world.draw.DrawBlock;

/**
 * A round pool of boiling liquid, shown while the block works (it fades in with the warmup): patches of lighter liquid
 * drift about, bubbles swell up and burst into a ring. Goes between the block's bottom and its top, whose window hides
 * the pool's edge.
 */
public class DrawBoiling extends DrawBlock {
   public Color color = Color.valueOf("b03643"), light = Color.valueOf("ff605e"), foam = Color.valueOf("ffb3a6");
   /** pool radius, world units */
   public float radius = 5.2F;
   public int bubbles = 9, patches = 4;
   /** ticks a bubble lives */
   public float bubbleLife = 55.0F;
   public float bubbleSize = 1.35F;

   @Override
   public void draw(Building build) {
      float warmup = build.warmup();
      if (warmup <= 0.001F) return;
      float time = build.totalProgress();

      Draw.color(this.color, warmup);
      Fill.circle(build.x, build.y, this.radius);

      Draw.color(this.light, warmup * 0.45F);
      for (int i = 0; i < this.patches; i++) {
         float a = time * (i % 2 == 0 ? 1.1F : -0.8F) + i * 360.0F / this.patches;
         float d = this.radius * (0.42F + 0.14F * Mathf.sin(time + i * 37.0F, 19.0F, 1.0F));
         Fill.circle(build.x + Mathf.cosDeg(a) * d, build.y + Mathf.sinDeg(a) * d, this.radius * (0.3F + 0.07F * Mathf.sin(time + i * 53.0F, 13.0F, 1.0F)));
      }

      for (int i = 0; i < this.bubbles; i++) {
         float t = time / this.bubbleLife + i / (float)this.bubbles;
         int turn = (int)t;
         float f = t - turn;
         // a new place and size every time the bubble comes up again
         int seed = build.id * 31 + i * 7919 + turn * 104729;
         float a = Mathf.randomSeed(seed, 360.0F);
         float d = Mathf.sqrt(Mathf.randomSeed(seed + 1, 1.0F)) * this.radius * 0.72F;
         float size = this.bubbleSize * (0.6F + Mathf.randomSeed(seed + 2, 0.6F));
         float x = build.x + Mathf.cosDeg(a) * d, y = build.y + Mathf.sinDeg(a) * d;
         if (f < 0.75F) {
            float r = size * Interp.pow2Out.apply(f / 0.75F);
            Draw.color(this.light, warmup);
            Fill.circle(x, y, r);
            Draw.color(this.foam, warmup * 0.9F);
            Fill.circle(x - r * 0.3F, y + r * 0.3F, r * 0.3F);
         } else {
            float b = (f - 0.75F) / 0.25F;
            Draw.color(this.foam, warmup * (1.0F - b));
            Lines.stroke(0.5F * (1.0F - b) + 0.1F);
            Lines.circle(x, y, size * (1.0F + b * 0.6F));
         }
      }
      Lines.stroke(1.0F);
      Draw.reset();
   }
}

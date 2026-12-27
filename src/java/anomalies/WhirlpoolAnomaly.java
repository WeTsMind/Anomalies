package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import java.util.Objects;
import mindustry.Vars;
import mindustry.entities.Units;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.world.Tile;

/**
 * Whirlpool: like the Vortex ("Выверт"), but it only appears on liquid tiles. It looks like a small spot of white waves
 * running around the centre (2x2 tiles). A ground or naval unit that comes within reach is grabbed, spun down the funnel
 * and thrown out at the end, and the whirlpool is gone.
 * The capture logic only runs on the server / single player (like every other anomaly); the picture is drawn on every client.
 */
public class WhirlpoolAnomaly extends Anomaly {
   /** grab radius, world units */
   static final float R = 10.0F;
   /** radius of the picture: 2x2 tiles = 16 world units across */
   static final float VIS = 8.0F;
   static final float SPIRAL_TICKS = 100.0F;
   /** rings of waves: radius, number of waves, length of a wave in degrees, speed in degrees per tick (clockwise, the inner rings are faster) */
   static final float[] RING_R = {1.8F, 3.6F, 5.4F};
   static final int[] RING_N = {2, 3, 4};
   static final float[] RING_LEN = {100.0F, 80.0F, 62.0F};
   static final float[] RING_SPEED = {5.4F, 3.7F, 2.6F};
   static final int SEGS = 9;
   static final Color deep = Color.valueOf("0d3b8c");
   static final Color mid = Color.valueOf("2f84e0");
   static final Color cyan = Color.valueOf("7fe3ff");
   static final Color foam = Color.valueOf("f2fcff");
   Unit target;
   float startR;
   float phase;
   float angle;

   public WhirlpoolAnomaly() {
      this.tileRadius = 1;
   }

   public Color color() {
      return mid;
   }

   /** True if the 3x3 area around the tile is all liquid floor (where a whirlpool is allowed to appear). */
   static boolean onLiquid(int tx, int ty) {
      for(int dx = -1; dx <= 1; ++dx) {
         for(int dy = -1; dy <= 1; ++dy) {
            Tile t = mindustry.Vars.world.tile(tx + dx, ty + dy);
            if (t == null || !t.floor().isLiquid) {
               return false;
            }
         }
      }

      return true;
   }

   public void update() {
      if (this.target != null) {
         if (!this.target.isValid()) {
            this.target = null;
         } else {
            this.phase += Time.delta / SPIRAL_TICKS;
            this.angle += (5.0F + 28.0F * this.phase) * Time.delta;
            float r = this.startR * Mathf.pow(Math.max(1.0F - this.phase, 0.0F), 1.3F);
            this.target.set(this.x + Mathf.cosDeg(this.angle) * r, this.y + Mathf.sinDeg(this.angle) * r);
            this.target.vel.setZero();
            this.target.rotation += 20.0F * Time.delta;
            if (this.phase >= 1.0F) {
               float a = Mathf.random(360.0F);
               this.target.set(this.x + Mathf.cosDeg(a) * 4.0F, this.y + Mathf.sinDeg(a) * 4.0F);
               this.target.vel.trns(a, 14.0F);
               this.target.damagePierce(20.0F);
               AnomalyFx.pulse.at(this.x, this.y, 40.0F, cyan);
               this.target = null;
               this.dead = true;
            }

         }
      } else {
         AnomalyManager.tmp.clear();
         Seq<Unit> list = AnomalyManager.tmp;
         Units.nearby(this.x - R - 16.0F, this.y - R - 16.0F, (R + 16.0F) * 2.0F, (R + 16.0F) * 2.0F, list::add);

         for(Unit u : list) {
            if (u.isValid() && !u.isFlying() && u.within(this.x, this.y, R)) {
               this.target = u;
               this.startR = Math.max(u.dst(this.x, this.y), 6.0F);
               this.angle = Angles.angle(this.x, this.y, u.x, u.y);
               this.phase = 0.0F;
               break;
            }
         }

      }
   }

   /** the layer without the liquid's own effect: right over the floor, under everything else */
   static final float FLOOR_Z = 9.0F;

   /** the middle is on a liquid that the game draws with its moving surface effect */
   boolean underSurface() {
      Tile t = Vars.world.tileWorld(this.x, this.y);
      return Vars.renderer.animateWater && t != null && t.floor().cacheLayer.liquid;
   }

   /**
    * The picture goes into the liquid itself, before the game puts the surface effect (ripples, glints) over it, so the
    * whirlpool is under that effect and only shows where there is liquid. With animated water off there is no such effect:
    * then it lies right on the floor.
    */
   public void draw() {
      if (this.underSurface()) {
         Vars.renderer.blocks.floor.drawUnderwater(() -> {
            AnomalyShaders.distortNow(this.x, this.y, 10.0F, this.fade(), AnomalyShaders.WHIRLPOOL);
            this.picture();
            Draw.color();
         });
      } else {
         AnomalyShaders.distort(this.x, this.y, 10.0F, this.fade(), AnomalyShaders.WHIRLPOOL, FLOOR_Z);
         Draw.z(FLOOR_Z);
         this.picture();
      }
      Drawf.light(this.x, this.y, 22.0F, cyan, 0.12F * this.fade());
      Draw.reset();
   }

   /** the waves and the foam */
   void picture() {
      float f = this.fade();
      if (AnomalyShaders.usable()) {
         f *= 0.8F; // semi-transparent: the twisted liquid underneath must stay visible
      }
      float t = Time.time;

      // only white waves, no pool: small curved crests with a wavy edge, running clockwise around the centre (2x2 tiles)
      for (int ring = 0; ring < RING_R.length; ++ring) {
         for (int j = 0; j < RING_N[ring]; ++j) {
            float head = ring * 41.0F + j * (360.0F / RING_N[ring]) - t * RING_SPEED[ring];
            float breathe = 0.3F * Mathf.sin(t * 0.05F + ring * 1.9F + j * 2.3F);

            // a soft wide wave, then its bright crest
            for (int layer = 0; layer < 2; layer++) {
               AnomalyDraw.begin();
               for (int i = 0; i <= 14; ++i) {
                  float k = i / 14.0F; // 0 = head, 1 = tail
                  float a = head + k * RING_LEN[ring] * 1.15F; // the tail trails behind the head
                  // the crest itself ripples, and its tail drifts outwards like a piece of a spiral
                  float r = RING_R[ring] + breathe + k * 0.9F + 0.35F * Mathf.sin(k * 9.0F - t * 0.18F + j * 1.7F);
                  AnomalyDraw.point(this.x + Mathf.cosDeg(a) * r, this.y + Mathf.sinDeg(a) * r,
                     layer == 0 ? 1.9F - 0.9F * k : 1.0F - 0.6F * k, (layer == 0 ? 0.4F : 1.0F) * (1.0F - k) * f);
               }
               AnomalyDraw.end(layer == 0 ? foam : Color.white);
            }

            AnomalyDraw.glow(this.x + Mathf.cosDeg(head) * (RING_R[ring] + breathe), this.y + Mathf.sinDeg(head) * (RING_R[ring] + breathe), 1.5F, Color.white, f);
         }
      }

      // drops of foam thrown off the outer waves
      for (int i = 0; i < 9; i++) {
         float k = (t * 0.014F + i * 0.111F) % 1.0F;
         float a = i * 137.5F - t * 2.6F * 0.6F - k * 40.0F;
         float r = 5.8F + 3.6F * k;
         AnomalyDraw.glow(this.x + Mathf.cosDeg(a) * r, this.y + Mathf.sinDeg(a) * r, 0.9F - 0.3F * k, Color.white, Mathf.clamp(k * 5.0F) * (1.0F - k) * f);
      }
   }
}

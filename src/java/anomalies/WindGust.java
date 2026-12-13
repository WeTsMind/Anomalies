package anomalies;

import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.struct.FloatSeq;
import arc.struct.IntIntMap;
import arc.struct.IntSeq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.OverlayFloor;

/**
 * Wind gust ("ветряной порыв"): a map feature, placed in the editor on the walls of the map like a wall ore (no cost,
 * not buildable). It is invisible in the game. From its wall tile the air blows out in the 4 directions, up to
 * {@link #LENGTH} blocks each way; a building or a wall of the map (another wind gust wall too) stops the flow there, so
 * a side closed right next to the wall gives no wind at all. Units inside a flow are blown along it until they leave it.
 *
 * The sprite (wind-gust.png) is only the icon for the editor.
 */
public class WindGust extends OverlayFloor {
   /** how far the wind reaches, blocks */
   public static final int LENGTH = 4;
   /** velocity added a tick to a unit in the flow (world units/tick); heavy units get less */
   public static final float PUSH = 0.28F;
   /** how often the flows are recomputed (buildings come and go), ticks */
   static final float REFRESH = 20.0F;
   static final Color STREAK = Color.valueOf("ffffff");
   static final Color DUST = Color.valueOf("d8dde6");
   static final Rand rand = new Rand();

   /** a wavy streak: a soft line that snakes along the flow, thin and faint at the tail, round and bright at the head */
   public static final Effect GUST = new Effect(42.0F, 60.0F, e -> {
      rand.setSeed(e.id);
      float len = rand.random(7.0F, 12.0F);
      float amp = rand.random(0.6F, 1.5F);
      float freq = rand.random(0.3F, 0.5F);
      float phase = rand.random(Mathf.PI2);
      float cos = Mathf.cosDeg(e.rotation), sin = Mathf.sinDeg(e.rotation);
      float head = e.fin(Interp.pow2Out) * 16.0F;
      // the tail stretches out at the start and pulls in at the end
      float stretch = len * Mathf.clamp(e.fslope() * 1.6F);
      float alpha = 0.6F * e.fslope();
      int seg = 10;
      float px = 0.0F, py = 0.0F;
      for (int i = 0; i <= seg; i++) {
         float f = i / (float)seg;
         float along = head - stretch * (1.0F - f);
         float off = amp * Mathf.sin(along * freq + phase - e.time * 0.12F);
         float x = e.x + cos * along - sin * off, y = e.y + sin * along + cos * off;
         if (i > 0) {
            Draw.color(STREAK, alpha * f);
            Lines.stroke(0.3F + 0.8F * f);
            Lines.line(px, py, x, y, false);
            Fill.circle(x, y, (0.3F + 0.8F * f) / 2.0F);
         }
         px = x;
         py = y;
      }
      Draw.reset();
   });

   /** a curl: a little spiral of air that rolls along the flow, drawn in and then wound up from its tail */
   public static final Effect CURL = new Effect(55.0F, 60.0F, e -> {
      rand.setSeed(e.id);
      float sign = rand.chance(0.5) ? 1.0F : -1.0F;
      float r0 = rand.random(2.4F, 3.6F);
      float turns = rand.random(1.1F, 1.5F);
      float cos = Mathf.cosDeg(e.rotation), sin = Mathf.sinDeg(e.rotation);
      float drift = e.fin(Interp.pow2Out) * 14.0F;
      float cx = e.x + cos * drift, cy = e.y + sin * drift;
      float shown = Mathf.clamp(e.fin() * 1.7F);
      float tail = Mathf.clamp(e.fin() * 1.7F - 0.7F);
      float spin = sign * e.time * 3.0F;
      int seg = 24;
      float px = 0.0F, py = 0.0F;
      boolean first = true;
      for (int i = 0; i <= seg; i++) {
         float t = Mathf.lerp(tail, shown, i / (float)seg);
         float ang = e.rotation - 90.0F * sign + sign * t * turns * 360.0F + spin;
         float r = r0 * (1.0F - 0.75F * t);
         float x = cx + Angles.trnsx(ang, r), y = cy + Angles.trnsy(ang, r);
         if (!first) {
            float k = (t - tail) / Math.max(0.001F, shown - tail);
            Draw.color(STREAK, 0.55F * e.fslope() * (0.25F + 0.75F * k));
            Lines.stroke(0.4F + 0.5F * (1.0F - t));
            Lines.line(px, py, x, y, false);
            Fill.circle(x, y, (0.4F + 0.5F * (1.0F - t)) / 2.0F);
         }
         first = false;
         px = x;
         py = y;
      }
      Draw.reset();
   });

   /** a speck of dust carried by the wind, wobbling a little */
   public static final Effect MOTE = new Effect(48.0F, 40.0F, e -> {
      rand.setSeed(e.id);
      float wob = rand.random(0.8F, 1.8F);
      float ph = rand.random(Mathf.PI2);
      float along = e.fin(Interp.pow2Out) * 20.0F;
      float off = wob * Mathf.sin(e.time * 0.18F + ph);
      float cos = Mathf.cosDeg(e.rotation), sin = Mathf.sinDeg(e.rotation);
      Draw.color(DUST, 0.8F * e.fslope());
      Fill.circle(e.x + cos * along - sin * off, e.y + sin * along + cos * off, 0.5F * e.fslope() + 0.15F);
      Draw.reset();
   });

   static WindGust instance;
   /** the wind gust walls of the loaded map (Tile.pos) */
   static final IntSeq sources = new IntSeq();
   /** wind per tile of the map (unit vectors summed), cleared and rebuilt every {@link #REFRESH} ticks */
   static float[] windX = new float[0], windY = new float[0];
   static final IntSeq windy = new IntSeq();
   /** the flows for the streaks: x, y of the first tile (world), direction 0..3, length in tiles */
   static final FloatSeq lanes = new FloatSeq();
   static float timer;
   /** wind turbines that the flows blow into: building pos -> bit mask of the flow directions (0..3) */
   static final IntIntMap turbines = new IntIntMap();

   /** how many sides (0..4) the wind blows into this turbine from, along its centre line */
   public static int flowsInto(mindustry.gen.Building b) {
      return Integer.bitCount(turbines.get(b.pos(), 0));
   }

   public WindGust(String name) {
      super(name);
      this.wallOre = true;
      this.variants = 0;
      this.needsSurface = false;
      instance = this;
   }

   /** invisible in the game (the editor shows the icon) */
   @Override
   public void drawBase(Tile tile) {
   }

   public static void initEvents() {
      Events.on(EventType.WorldLoadEvent.class, e -> loadMap());
      Events.run(EventType.Trigger.update, WindGust::update);
   }

   static void loadMap() {
      sources.clear();
      windy.clear();
      lanes.clear();
      turbines.clear();
      timer = REFRESH;
      if (instance == null || Vars.world == null) return;
      int n = Vars.world.width() * Vars.world.height();
      windX = new float[n];
      windY = new float[n];
      for (Tile t : Vars.world.tiles) if (t.overlay() == instance) sources.add(t.pos());
      rebuild();
   }

   static boolean blocked(Tile t) {
      // any building or wall of the map (other wind gust walls included) closes the way
      return t == null || t.solid() || t.build != null || !t.block().isAir();
   }

   static void rebuild() {
      for (int i = 0; i < windy.size; i++) {
         int k = windy.get(i);
         windX[k] = 0.0F;
         windY[k] = 0.0F;
      }
      windy.clear();
      lanes.clear();
      turbines.clear();
      int w = Vars.world.width();
      for (int s = 0; s < sources.size; s++) {
         Tile src = Vars.world.tile(sources.get(s));
         // the wind comes out of a wall: gone with the wall (cut out) or the overlay
         if (src == null || src.overlay() != instance || !src.block().isStatic()) continue;
         for (int d = 0; d < 4; d++) {
            int dx = arc.math.geom.Geometry.d4x(d);
            int dy = arc.math.geom.Geometry.d4y(d);
            int len = 0;
            for (int i = 1; i <= LENGTH; i++) {
               Tile t = Vars.world.tile(src.x + dx * i, src.y + dy * i);
               if (blocked(t)) {
                  // a wind turbine that the lane hits along its centre line catches this flow
                  if (t != null && t.build instanceof WindTurbine.WindTurbineBuild) {
                     Tile c = t.build.tile;
                     if (dx == 0 ? src.x == c.x : src.y == c.y) turbines.put(t.build.pos(), turbines.get(t.build.pos(), 0) | (1 << d));
                  }
                  break;
               }
               int k = t.y * w + t.x;
               if (windX[k] == 0.0F && windY[k] == 0.0F) windy.add(k);
               windX[k] += dx;
               windY[k] += dy;
               len = i;
            }
            if (len > 0) lanes.add((src.x + dx) * Vars.tilesize, (src.y + dy) * Vars.tilesize, d, len);
         }
      }
   }

   /** puts an effect at a random spot of lane i (offset in {@link #lanes}) so that it ends inside the lane after travelling */
   static void spawn(Effect fx, int i, int len, float travel, float spread) {
      int d = (int)lanes.get(i + 2);
      float start = -Vars.tilesize / 2.0F;
      float end = len * Vars.tilesize - Vars.tilesize / 2.0F - travel;
      float along = end > start ? Mathf.random(start, end) : start;
      float across = Mathf.range(spread);
      float dx = arc.math.geom.Geometry.d4x(d), dy = arc.math.geom.Geometry.d4y(d);
      fx.at(lanes.get(i) + dx * along - dy * across, lanes.get(i + 1) + dy * along + dx * across, d * 90.0F);
   }

   static void update() {
      if (instance == null || sources.isEmpty() || !Vars.state.isGame() || Vars.state.isPaused()) return;
      timer += Time.delta;
      if (timer >= REFRESH) {
         timer = 0.0F;
         rebuild();
      }
      if (windy.isEmpty()) return;
      int w = Vars.world.width(), h = Vars.world.height();
      Groups.unit.each(u -> {
         int tx = Math.round(u.x / Vars.tilesize), ty = Math.round(u.y / Vars.tilesize);
         if (tx < 0 || ty < 0 || tx >= w || ty >= h) return;
         int k = ty * w + tx;
         float fx = windX[k], fy = windY[k];
         if (fx == 0.0F && fy == 0.0F) return;
         float push = PUSH / Math.max(1.0F, u.hitSize / 10.0F) * Time.delta;
         u.vel.add(fx * push, fy * push);
      });
      // streaks along the flows
      if (!Vars.headless) {
         for (int i = 0; i < lanes.size; i += 4) {
            int len = (int)lanes.get(i + 3);
            if (Mathf.chanceDelta(0.035F * len)) spawn(GUST, i, len, 14.0F, Vars.tilesize / 2.0F - 1.0F);
            if (Mathf.chanceDelta(0.007F * len)) spawn(CURL, i, len, 14.0F, Vars.tilesize / 2.0F - 3.0F);
            if (Mathf.chanceDelta(0.02F * len)) spawn(MOTE, i, len, 18.0F, Vars.tilesize / 2.0F - 1.0F);
         }
      }
   }
}

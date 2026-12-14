package anomalies;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.math.Mathf;
import arc.struct.FloatSeq;
import arc.struct.IntIntMap;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.graphics.Layer;
import mindustry.graphics.Trail;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.OverlayFloor;

/**
 * Wind gust ("ветряной порыв"): a map feature, placed in the editor on the walls of the map like a wall ore (no cost,
 * not buildable). It is invisible in the game. From its wall tile the air blows out in the 4 directions, up to
 * {@link #LENGTH} blocks each way; a building or a wall of the map (another wind gust wall too) stops the flow there, so
 * a side closed right next to the wall gives no wind at all. Units inside a flow are blown along it until they leave it.
 *
 * The air is drawn with wisps: each is a single point that flies along the flow, swaying from side to side and now and
 * then looping round, and leaves a fading trail behind it (the vanilla {@link Trail}), so the curves and loops are
 * just the path it took. They are plain objects (no entities), only made for the flows on the screen.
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

   /** wisps: at most this many at once, new ones a tick at most */
   static final int MAX_WISPS = 90;
   static final float MAX_SPAWN = 1.5F;
   /** world units a tick a wisp flies */
   static final float WISP_SPEED = 0.6F;
   /** sway of the heading, degrees */
   static final float SWAY = 22.0F;
   /** ticks a loop takes (its radius is WISP_SPEED * LOOP_TIME / 2pi) */
   static final float LOOP_TIME = 26.0F;
   static final int TRAIL = 11;

   static WindGust instance;
   /** the wind gust walls of the loaded map (Tile.pos) */
   static final IntSeq sources = new IntSeq();
   /** wind per tile of the map (unit vectors summed), cleared and rebuilt every {@link #REFRESH} ticks */
   static float[] windX = new float[0], windY = new float[0];
   static final IntSeq windy = new IntSeq();
   /** the flows for the wisps: x, y of the first tile (world), direction 0..3, length in tiles */
   static final FloatSeq lanes = new FloatSeq();
   static float timer;
   /** what is left of the spawn allowance (refills with time) */
   static float budget;
   static int cursor;
   /** wind turbines that the flows blow into: building pos -> bit mask of the flow directions (0..3) */
   static final IntIntMap turbines = new IntIntMap();

   static final Seq<Wisp> wisps = new Seq<>(false);
   static final Seq<Wisp> freeWisps = new Seq<>(false);
   static final Color tmpColor = new Color();

   /** one point of air and its trail */
   static class Wisp {
      final Trail trail = new Trail(TRAIL);
      float x, y, dir, time, life, phase, freq, loopAt, loopSign;
      boolean loops;
   }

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
      Events.run(EventType.Trigger.draw, WindGust::draw);
   }

   static void loadMap() {
      sources.clear();
      windy.clear();
      lanes.clear();
      turbines.clear();
      freeWisps.addAll(wisps);
      wisps.clear();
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

   /** starts a wisp at a random spot of lane i (offset in {@link #lanes}); it lives until it would leave the lane */
   static void spawn(int i, int len) {
      int d = (int)lanes.get(i + 2);
      float start = -Vars.tilesize / 2.0F;
      float end = len * Vars.tilesize - Vars.tilesize / 2.0F;
      float along = Mathf.random(start, Math.max(start, end - 10.0F));
      float across = Mathf.range(Vars.tilesize / 2.0F - 1.5F);
      float dx = arc.math.geom.Geometry.d4x(d), dy = arc.math.geom.Geometry.d4y(d);
      Wisp w = freeWisps.isEmpty() ? new Wisp() : freeWisps.pop();
      w.trail.clear();
      w.x = lanes.get(i) + dx * along - dy * across;
      w.y = lanes.get(i + 1) + dy * along + dx * across;
      w.dir = d * 90.0F;
      w.time = 0.0F;
      w.phase = Mathf.random(Mathf.PI2);
      w.freq = Mathf.random(0.09F, 0.15F);
      float flight = (end - along) / WISP_SPEED;
      // some wisps loop once on the way (a loop does not take them further)
      w.loops = Mathf.chance(0.3) && flight > 20.0F;
      w.loopAt = Mathf.random(0.25F, 0.6F) * flight;
      w.loopSign = Mathf.sign(Mathf.chance(0.5));
      w.life = flight + (w.loops ? LOOP_TIME : 0.0F);
      wisps.add(w);
      budget -= 1.0F;
   }

   static void update() {
      if (instance == null || sources.isEmpty() || !Vars.state.isGame() || Vars.state.isPaused()) return;
      timer += Time.delta;
      if (timer >= REFRESH) {
         timer = 0.0F;
         rebuild();
      }
      if (!Vars.headless) updateWisps();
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
   }

   static void updateWisps() {
      // move the wisps; a dead one stays until its trail has shrunk away
      for (int i = wisps.size - 1; i >= 0; i--) {
         Wisp w = wisps.get(i);
         w.time += Time.delta;
         if (w.time < w.life) {
            float head = w.dir + SWAY * Mathf.sin(w.time * w.freq + w.phase);
            if (w.loops && w.time > w.loopAt) head += w.loopSign * 360.0F * Mathf.clamp((w.time - w.loopAt) / LOOP_TIME);
            w.x += Mathf.cosDeg(head) * WISP_SPEED * Time.delta;
            w.y += Mathf.sinDeg(head) * WISP_SPEED * Time.delta;
            w.trail.update(w.x, w.y);
         } else {
            w.trail.shorten();
            if (w.trail.size() == 0) {
               wisps.remove(i);
               freeWisps.add(w);
            }
         }
      }
      // new ones only for the flows on the screen, a few a tick, the flows taking turns
      if (lanes.isEmpty()) return;
      Core.camera.bounds(Tmp.r1).grow(Vars.tilesize * 4.0F);
      budget = Math.min(budget + MAX_SPAWN * Time.delta, MAX_SPAWN * 2.0F);
      int count = lanes.size / 4;
      for (int n = 0; n < count && budget >= 1.0F && wisps.size < MAX_WISPS; n++) {
         cursor = (cursor + 1) % count;
         int i = cursor * 4;
         if (!Tmp.r1.contains(lanes.get(i), lanes.get(i + 1))) continue;
         int len = (int)lanes.get(i + 3);
         if (Mathf.chanceDelta(0.03F * len)) spawn(i, len);
      }
   }

   static void draw() {
      if (wisps.isEmpty() || !Vars.state.isGame()) return;
      Core.camera.bounds(Tmp.r1).grow(Vars.tilesize * 3.0F);
      Draw.z(Layer.effect);
      for (int i = 0; i < wisps.size; i++) {
         Wisp w = wisps.get(i);
         if (!Tmp.r1.contains(w.x, w.y)) continue;
         // fades in at the start, out at the end
         float a = Mathf.clamp(w.time / 10.0F) * Mathf.clamp((w.life - w.time) / 14.0F + 0.35F);
         w.trail.draw(tmpColor.set(STREAK).a(0.5F * a), 0.75F);
      }
      Draw.reset();
   }
}

package anomalies;

import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.FloatSeq;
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
   static final Color STREAK = Color.valueOf("ffffffa0");

   public static final Effect GUST = new Effect(36.0F, e -> {
      Draw.color(STREAK, e.fslope());
      Lines.stroke(0.9F);
      float d = e.fin() * 10.0F;
      Lines.lineAngle(e.x + Angles.trnsx(e.rotation, d), e.y + Angles.trnsy(e.rotation, d), e.rotation, 3.0F + e.fslope() * 3.0F);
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
               if (blocked(t)) break;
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
            if (!Mathf.chanceDelta(0.035F * len)) continue;
            int d = (int)lanes.get(i + 2);
            float along = Mathf.random(0.0F, len - 1) * Vars.tilesize - Vars.tilesize / 2.0F;
            float across = Mathf.range(Vars.tilesize / 2.0F - 1.0F);
            float dx = arc.math.geom.Geometry.d4x(d), dy = arc.math.geom.Geometry.d4y(d);
            GUST.at(lanes.get(i) + dx * along - dy * across, lanes.get(i + 1) + dy * along + dx * across, d * 90.0F);
         }
      }
   }
}

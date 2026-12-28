package anomalies;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.core.Renderer;
import mindustry.entities.bullet.BasicBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.gen.UnitEntity;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * Seraph: the winged core unit, a chain of segments like TEST01 (slide.ase, 256x256 canvas moved down by 90 px).
 * - seraph.png: the head, turns together with the unit; the big wings (0, 1) sit on it;
 * - seraph-seg-1.png, seraph-seg-2.png, seraph-cell.png (team colour): each hangs from the previous one and follows its angle
 *   with a lag, so the body bends when the unit turns; the small wings (2, 3) sit on the first one, the engine flame on the last.
 */
public class SeraphUnit extends UnitType {
   /** distance from the centre of the previous segment to the centre of this one, world units (the first is measured from the unit centre) */
   static final float[] DIST = {2.0F, 3.375F, 3.125F};
   /** how fast a segment follows the previous one (bigger = stiffer) */
   static final float[] FOLLOW = {0.24F, 0.20F, 0.16F};
   /** the biggest bend between two neighbours, degrees: the Seraph turns fast, without a limit the segments would come apart */
   static final float MAX_BEND = 28.0F;
   /** the engine flame: distance behind the centre of the last segment, and its radius */
   static final float FLAME_BACK = 3.2F, FLAME = 1.4F;
   static final int FLAME_TRAIL = 14;
   static final Map<Unit, float[]> bends = new WeakHashMap();
   static final Map<Unit, mindustry.graphics.Trail> flames = new WeakHashMap();
   /** x, y, angle of the three segments, filled by chain() */
   static final float[] seg = new float[9];
   static final float[] base = new float[3];
   final TextureRegion[] segRegions = new TextureRegion[3];
   /** the sprites share one 256x256 canvas (4 px = 1 world unit); the unit centre is the canvas centre */
   static final float CENTER = 128.0F;
   // wing root in sprite pixels (256x256, y down) and fold side (+1 left, -1 right): front (big) wings left / right, rear (small) wings left / right
   static final float[][] WINGS = new float[][]{{115.0F, 119.0F, 1.0F}, {141.0F, 119.0F, -1.0F}, {119.0F, 137.0F, 1.0F}, {137.0F, 137.0F, -1.0F}};
   static final float FOLD = 36.0F;
   // wing tips (sprite px): the outer lower corners, where the trails start
   static final float[][] TIPS = new float[][]{{73.5F, 155.5F}, {182.5F, 155.5F}, {88.0F, 159.5F}, {168.0F, 159.5F}};
   static final Color ENGINE = Color.valueOf("ffd633");
   /** the wings and their trails are painted in the team colour */
   static final Color tail = new Color(), head = new Color(), core = new Color(), glow = new Color();
   /** half width of the ribbon at the wing tip, world units (thin) */
   static final float TRAIL_HALF = 0.3F;
   static final int TRAIL_LEN = 34;
   static final Map<Unit, WingTrail[]> trails = new WeakHashMap();
   static final float[] tmp = new float[2];

   /** Lets the segments follow the head, one behind another; called once a tick. */
   static void bend(Unit unit) {
      float[] a = angles(unit);
      float prev = unit.rotation;
      for (int i = 0; i < a.length; ++i) {
         a[i] = Mathf.slerpDelta(a[i], prev, FOLLOW[i]);
         float off = Mathf.mod(a[i] - prev + 180.0F, 360.0F) - 180.0F;
         a[i] = prev = prev + Mathf.clamp(off, -MAX_BEND, MAX_BEND);
      }
   }

   static float[] angles(Unit unit) {
      float[] a = bends.get(unit);
      if (a == null) {
         a = new float[DIST.length];
         java.util.Arrays.fill(a, unit.rotation);
         bends.put(unit, a);
      }
      return a;
   }

   /** Fills seg: every segment hangs behind the previous one, along the angle of the previous one. */
   static void chain(Unit unit) {
      float[] a = angles(unit);
      float x = unit.x, y = unit.y, ang = unit.rotation;
      for (int i = 0; i < a.length; ++i) {
         x -= Mathf.cosDeg(ang) * DIST[i];
         y -= Mathf.sinDeg(ang) * DIST[i];
         ang = a[i];
         seg[i * 3] = x;
         seg[i * 3 + 1] = y;
         seg[i * 3 + 2] = ang;
      }
   }

   /** Where the wing's sprite canvas is centred, and its angle: the unit itself for the big wings, the first segment for the small ones. */
   static void wingBase(Unit unit, int wing) {
      if (wing < 2) {
         base[0] = unit.x;
         base[1] = unit.y;
         base[2] = unit.rotation;
         return;
      }
      chain(unit);
      base[0] = seg[0] + Mathf.cosDeg(seg[2]) * DIST[0];
      base[1] = seg[1] + Mathf.sinDeg(seg[2]) * DIST[0];
      base[2] = seg[2];
   }

   /** World position of the engine flame. */
   static void flamePoint(Unit unit, float[] out) {
      chain(unit);
      out[0] = seg[6] - Mathf.cosDeg(seg[8]) * FLAME_BACK;
      out[1] = seg[7] - Mathf.sinDeg(seg[8]) * FLAME_BACK;
   }

   final TextureRegion[] wingRegions = new TextureRegion[4];

   public SeraphUnit(String var1) {
      super(var1);
      this.constructor = UnitEntity::create;
      this.alwaysUnlocked = true;
      this.isEnemy = false;
      this.flying = true;
      this.lowAltitude = true;
      this.health = 350.0F;
      this.speed = 3.0F;
      this.accel = 0.07F;
      this.drag = 0.06F;
      this.hitSize = 14.0F;
      this.rotateSpeed = 10.0F;
      this.omniMovement = false;
      this.faceTarget = false;
      this.buildSpeed = 0.8F;
      this.mineTier = 1;
      this.mineSpeed = 0.5F;
      // copper (hardness 1), lead (1) and scrap (0) are all within tier 1
      this.mineItems = Seq.with(Items.copper, Items.lead, Items.scrap);
      this.mineFloor = true;
      this.mineWalls = false;
      this.itemCapacity = 30;
      // the flame and its trail are drawn by this class at the end of the bending tail (see drawFlame)
      this.engineSize = 0.0F;
      this.engineColor = ENGINE;
      this.trailLength = 0;
      this.outlines = false;
      this.drawCell = false; // the team-coloured cell is the last segment of the tail
      // no shooting: the yellow repair beam of the Erekir core units (Evoke's settings): aimed by the player like a gun,
      // repairs buildings and burns anomalies (see AnomalyBeam). It turns towards the cursor by itself, since the Seraph doesn't face where it aims.
      AnomalyBeam beam = new AnomalyBeam("");
      beam.x = 0.0F;
      beam.y = 4.0F;
      beam.shootY = 0.0F;
      beam.mirror = false;
      beam.rotate = true;
      beam.rotateSpeed = 20.0F;
      beam.widthSinMag = 0.11F;
      beam.reload = 20.0F;
      beam.beamWidth = 0.7F;
      beam.repairSpeed = 3.1F;
      beam.fractionRepairSpeed = 0.06F;
      beam.shootCone = 15.0F;
      beam.targetUnits = false;
      beam.targetBuildings = true;
      beam.autoTarget = false;
      beam.controllable = true;
      beam.laserColor = Pal.accent;
      beam.healColor = Pal.accent;
      beam.bullet = new BulletType() {{
         this.maxRange = 60.0F;
      }};
      this.weapons.add(beam);
   }

   /** The cell colour: the plain team colour, same as the team details of the Ophan. */
   static Color vivid(mindustry.game.Team t) {
      return Tmp.c2.set(t.color);
   }

   public void load() {
      super.load();

      for(int var1 = 0; var1 < 4; ++var1) {
         this.wingRegions[var1] = Core.atlas.find(this.name + "-wing-" + var1);
      }

      this.segRegions[0] = Core.atlas.find(this.name + "-seg-1");
      this.segRegions[1] = Core.atlas.find(this.name + "-seg-2");
      this.segRegions[2] = Core.atlas.find(this.name + "-cell");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion var2 = Core.atlas.find(this.name + "-icon");
         this.fullIcon = var2;
         this.uiIcon = var2;
      }

   }

   public void update(Unit var1) {
      super.update(var1);
      // while the lids open the Seraph sits inside the core (the core draws it); then it flies out
      float var0 = SeraphAnim.age(var1);
      if (var0 < SeraphAnim.OPEN_END) {
         CoreBlock.CoreBuild var9 = var1.closestCore();
         if (var9 != null) var1.set(var9.x, var9.y);
         var1.vel.setZero();
         var1.isShooting(false);
      } else if (var0 < 1.0E8F && SeraphAnim.released.add(var1)) {
         var1.impulse(0.0F, 3.0F);
      }

      if (!Vars.headless) {
         bend(var1);
         mindustry.graphics.Trail flame = flames.get(var1);
         if (flame == null) flames.put(var1, flame = new mindustry.graphics.Trail(FLAME_TRAIL));
         flamePoint(var1, tmp);
         if (SeraphAnim.age(var1) < SeraphAnim.OPEN_END) flame.clear();
         else flame.update(tmp[0], tmp[1]);
         float var2 = SeraphAnim.age(var1);
         WingTrail[] var3 = trails.get(var1);
         if (var3 == null) {
            var3 = new WingTrail[4];
            for(int var6 = 0; var6 < 4; ++var6) {
               var3[var6] = new WingTrail(TRAIL_LEN);
            }

            trails.put(var1, var3);
         }

         if (var2 < 36.0F) {
            for(int var6 = 0; var6 < 4; ++var6) {
               var3[var6].clear();
            }
         } else {
            float var4 = SeraphAnim.wings(var2);

            // one thin ribbon per wing (mitred joints, see WingTrail), so there are no visible seams between segments
            for(int var6 = 0; var6 < 4; ++var6) {
               wingPoint(var1, var6, TIPS[var6][0], TIPS[var6][1], var4, tmp);
               var3[var6].add(tmp[0], tmp[1]);
            }

         }
      }
   }

   /** no shadow and no dark soft blob under the unit */
   public void drawShadow(Unit unit) {
   }

   public void drawSoftShadow(Unit unit) {
   }

   public void drawSoftShadow(float x, float y, float rotation, float alpha) {
   }

   public void draw(Unit var1) {
      float var2 = SeraphAnim.age(var1);
      if (var2 < SeraphAnim.OPEN_END) return;
      if (var2 >= 36.0F) {
         float var3 = SeraphAnim.wingAlpha(var2);
         this.drawTrails(var1, var3);
         this.drawWings(var1, SeraphAnim.wings(var2), var3);
      }

      this.drawFlame(var1);
      this.drawTail(var1);
      super.draw(var1);
   }

   /** The segments behind the head, from the end of the tail forward; all on the body layer (see UnitZ), the head covers them. */
   void drawTail(Unit unit) {
      Draw.z(UnitZ.of(this, unit));
      chain(unit);
      for (int i = this.segRegions.length - 1; i >= 0; --i) {
         this.applyColor(unit);
         if (i == 2) Draw.color(TeamTint.cell(unit));
         Draw.rect(this.segRegions[i], seg[i * 3], seg[i * 3 + 1], seg[i * 3 + 2] - 90.0F);
         Draw.reset();
      }
   }

   /** The usual flyer flame with its sharp trail, sticking out from under the last segment. */
   void drawFlame(Unit unit) {
      float scale = unit.elevation;
      if (scale <= 0.0F) return;
      float size = (FLAME + Mathf.absin(Time.time, 2.0F, FLAME / 4.0F)) * scale;
      Draw.z(UnitZ.of(this, unit));
      mindustry.graphics.Trail trail = flames.get(unit);
      if (trail != null) trail.draw(ENGINE, size * 0.5F);
      flamePoint(unit, tmp);
      Draw.color(ENGINE);
      Fill.circle(tmp[0], tmp[1], size);
      Draw.color(Color.white);
      Fill.circle(tmp[0] + Mathf.cosDeg(seg[8]), tmp[1] + Mathf.sinDeg(seg[8]), size / 2.0F);
      Draw.reset();
   }

   void drawWings(Unit unit, float spread, float alpha) {
      // the wings go on the body layer, before the body (see UnitZ); constant light, no pulsing
      Draw.z(UnitZ.of(this, unit));
      Draw.blend(Blending.additive);
      for (int pass = 0; pass < 2; ++pass) {
         for (int i = 0; i < 4; ++i) {
            wingPoint(unit, i, CENTER, CENTER, spread, tmp);
            float rot = base[2] - 90.0F + WINGS[i][2] * FOLD * (1.0F - spread);
            if (pass == 0) {
               Draw.color(TeamTint.cell(unit), 0.3F * alpha);
               Draw.rect(this.wingRegions[i], tmp[0], tmp[1], rot);
            } else {
               glow.set(TeamTint.cell(unit)).lerp(Color.white, 0.25F); // like the cell: grey and pulsing when damaged
               Draw.color(glow, 0.45F * alpha);
               Draw.rect(this.wingRegions[i], tmp[0], tmp[1], rot);
               Draw.color(glow, 0.14F * alpha);
               Draw.rect(this.wingRegions[i], tmp[0], tmp[1], 72.0F, 72.0F, rot);
            }
         }
      }
      Draw.blend();
      Draw.reset();
   }
   /** World position of a wing sprite pixel (y down) with the wing folded by (1 - p); leaves the wing's place in base. */
   static void wingPoint(Unit var0, int var1, float var2, float var3, float var4, float[] var5) {
      wingBase(var0, var1);
      float var6 = base[2] - 90.0F;
      float var7 = Mathf.cosDeg(var6);
      float var8 = Mathf.sinDeg(var6);
      float var9 = (WINGS[var1][0] - CENTER) / 4.0F;
      float var10 = (CENTER - WINGS[var1][1]) / 4.0F;
      float var11 = WINGS[var1][2] * 36.0F * (1.0F - var4);
      float var12 = Mathf.cosDeg(var11);
      float var13 = Mathf.sinDeg(var11);
      float var14 = (var2 - CENTER) / 4.0F - var9;
      float var15 = (CENTER - var3) / 4.0F - var10;
      float var16 = var9 + var14 * var12 - var15 * var13;
      float var17 = var10 + var14 * var13 + var15 * var12;
      var5[0] = base[0] + var16 * var7 - var17 * var8;
      var5[1] = base[1] + var16 * var8 + var17 * var7;
   }

   /** The mining beam: yellow laser with a white core, see MineBeam. */
   @Override
   public void drawMiningBeam(Unit unit, float px, float py) {
      MineBeam.draw(unit, px, py);
   }

   void drawTrails(Unit var1, float var2) {
      WingTrail[] var3 = trails.get(var1);
      if (var3 != null) {
         float var4 = var1.elevation > 0.5F ? (this.lowAltitude ? Layer.flyingUnitLow : Layer.flyingUnit) : this.groundLayer;
         Draw.z(var4 - 0.035F);
         Draw.blend(Blending.additive);
         float var8 = SeraphAnim.wings(SeraphAnim.age(var1));

         for(int var7 = 0; var7 < 4; ++var7) {
            wingPoint(var1, var7, TIPS[var7][0], TIPS[var7][1], var8, tmp);
            var3[var7].live(tmp[0], tmp[1]);
            // team colour ribbon with a brighter thin core
            tail.set(var1.team.color);
            head.set(var1.team.color).lerp(Color.white, 0.45F);
            core.set(head).lerp(Color.white, 0.6F);
            var3[var7].draw(tail, head, TRAIL_HALF, var2);
            var3[var7].draw(head, core, TRAIL_HALF * 0.5F, var2);
         }

         Draw.blend();
         Draw.reset();
      }
   }

   /** Fixed-length point history drawn as ONE ribbon: neighbouring quads share the same mitred edge, so there are no gaps or double-bright overlaps. */
   static class WingTrail {
      final float[] pts;
      int n;
      /** current (this frame) position of the wing end: the ribbon always starts exactly on the wing */
      float liveX, liveY;
      boolean live;
      /** frames spent standing still since the last new point */
      int idle;

      WingTrail(int len) {
         pts = new float[len * 2];
      }

      void clear() {
         n = 0;
         idle = 0;
         live = false;
      }

      void live(float x, float y) {
         liveX = x;
         liveY = y;
         live = true;
      }

      float gx(int i) {
         return i < n ? pts[i * 2] : liveX;
      }

      float gy(int i) {
         return i < n ? pts[i * 2 + 1] : liveY;
      }

      int size() {
         return n;
      }

      void add(float x, float y) {
         int max = pts.length / 2;
         if (n > 0) {
            float dx = x - pts[(n - 1) * 2], dy = y - pts[(n - 1) * 2 + 1];
            if (dx * dx + dy * dy < 0.0004F) {
               // standing still (mining, building, hovering): do not pile up points, and let the old ones fade away,
               // otherwise the trail would hang there forever
               if (++idle >= 2) {
                  idle = 0;
                  System.arraycopy(pts, 2, pts, 0, pts.length - 2);
                  n--;
               }
               return;
            }
            idle = 0;
         }
         if (n == max) {
            System.arraycopy(pts, 2, pts, 0, pts.length - 2);
            n--;
         }
         pts[n * 2] = x;
         pts[n * 2 + 1] = y;
         n++;
      }

      void draw(Color tail, Color head, float half, float alpha) {
         int m = n + (live && n > 0 ? 1 : 0);
         if (m < 2) return;
         float px = 0.0F, py = 1.0F; // last valid normal
         float lx = 0.0F, ly = 0.0F, lc = 0.0F; // previous left/right/colour
         float rx = 0.0F, ry = 0.0F;
         for(int i = 0; i < m; ++i) {
            int a = Math.max(i - 1, 0), b = Math.min(i + 1, m - 1);
            float dx = gx(b) - gx(a), dy = gy(b) - gy(a);
            float len = (float)Math.sqrt(dx * dx + dy * dy);
            if (len > 1.0E-4F) {
               px = -dy / len;
               py = dx / len;
            }
            float t = i / (float)(m - 1); // 0 = tail, 1 = wing tip
            float w = half * t;
            float c = Tmp.c1.set(tail).lerp(head, t).a(alpha * t * t).toFloatBits();
            float x = gx(i), y = gy(i);
            float ax = x + px * w, ay = y + py * w, bx = x - px * w, by = y - py * w;
            if (i > 0) {
               Fill.quad(lx, ly, lc, rx, ry, lc, bx, by, c, ax, ay, c);
            }
            lx = ax; ly = ay; rx = bx; ry = by; lc = c;
         }
      }
   }
}

package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import java.util.Map;
import java.util.WeakHashMap;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.gen.Legsc;
import mindustry.gen.LegsUnit;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.type.Item;
import mindustry.type.UnitType;

/**
 * Cesar: a hovering core unit with a bending tail of four segments, like TEST01 (cesear.ase, 64x128 canvas, 4 px = 1 world unit).
 * - cesar.png the head and cesar-cell.png its team-coloured cell turn together with the unit;
 * - cesar-seg-1..4.png: each hangs from the previous one and follows its angle with a lag;
 * - a yellow hexagon of hover rings spreads from under the head;
 * - it mines copper and lead only, the laser starts at the end of the last segment, so it turns its tail to the ore.
 * The entity is a legged unit without legs: it hovers over buildings and deep water, only the depth of a rock massif stops it, like the Ophan. A plain hover
 * unit is solid to buildings and would be destroyed right inside the core it appears from.
 */
public class CesarUnit extends UnitType {
   /** distance from the centre of the previous segment to the centre of this one, world units (the first is measured from the unit centre) */
   static final float[] DIST = {7.25F, 3.75F, 3.625F, 3.625F};
   /** how fast a segment follows the previous one (bigger = stiffer) */
   static final float[] FOLLOW = {0.24F, 0.21F, 0.19F, 0.17F};
   /** the biggest bend between two neighbours, degrees, so the segments never come apart */
   static final float MAX_BEND = 28.0F;
   /** from the centre of the last segment to the notch at its end, where the mining laser starts */
   static final float LASER_BACK = 2.75F;
   static final Color HOVER = Color.valueOf("ffd27e");
   static final float HOVER_RADIUS = 12.5F, HOVER_STROKE = 3.0F, HOVER_PHASE = 90.0F;
   static final int HOVER_RINGS = 2;
   static final Map<Unit, float[]> bends = new WeakHashMap<>();
   /** x, y, angle of the segments, filled by chain() */
   static final float[] seg = new float[DIST.length * 3];
   final TextureRegion[] segRegions = new TextureRegion[DIST.length];

   public CesarUnit(String name) {
      super(name);
      this.constructor = LegsUnit::create;
      this.alwaysUnlocked = true;
      this.isEnemy = false;
      this.health = 350.0F;
      this.speed = 2.0F; // 15 blocks a second
      this.accel = 0.1F;
      this.drag = 0.08F;
      this.hitSize = 14.0F;
      this.rotateSpeed = 6.0F;
      this.faceTarget = false;
      this.outlines = false;
      this.drawCell = true;
      this.engineSize = 0.0F;
      this.itemCapacity = 30;
      this.buildSpeed = 1.5F;

      this.legCount = 0;
      this.allowLegStep = true;
      this.legPhysicsLayer = false;
      this.hovering = true;
      this.canDrown = false;
      this.groundLayer = Layer.legUnit - 1.0F;

      // one item takes 50 + 15 = 65 ticks at speed 1, whatever the ore: 60 ticks here (a hair more, so rounding never adds a tick)
      this.mineTier = 1;
      this.mineSpeed = 65.0F / 60.0F + 0.001F;
      this.mineHardnessScaling = false;
      this.mineItems = Seq.with(Items.copper, Items.lead);
      this.mineFloor = true;
      this.mineWalls = false;
   }

   public void load() {
      super.load();
      for (int i = 0; i < this.segRegions.length; ++i) this.segRegions[i] = Core.atlas.find(this.name + "-seg-" + (i + 1));
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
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

   @Override
   public void update(Unit unit) {
      super.update(unit);
      if (unit.mineTile != null) {
         Item item = unit.getMineResult(unit.mineTile);
         if (item != Items.copper && item != Items.lead) unit.mineTile = null;
      }
      // the game turns the unit's nose to the ore: turn the tail there instead (twice as fast, to undo that turn as well)
      if (unit.mineTile != null && !unit.activelyBuilding() && !unit.isRemote()) {
         unit.rotation = Angles.moveToward(unit.rotation, unit.angleTo(unit.mineTile) + 180.0F, this.rotateSpeed * 2.0F * Time.delta);
      }
      if (!Vars.headless) bend(unit);
   }

   /** no shadow and no dark soft blob under the unit */
   @Override
   public void drawShadow(Unit unit) {
   }

   public void drawSoftShadow(Unit unit) {
   }

   public void drawSoftShadow(float x, float y, float rotation, float alpha) {
   }

   @Override
   public <T extends Unit & Legsc> void drawLegs(T unit) {
   }

   @Override
   public void draw(Unit unit) {
      // everything on the body layer, from the ground up (see UnitZ): hover rings, the tail from its end, then the head
      float z = UnitZ.of(this, unit);
      Draw.z(z);
      this.drawHover(unit);
      chain(unit);
      for (int i = this.segRegions.length - 1; i >= 0; --i) {
         this.applyColor(unit);
         Draw.rect(this.segRegions[i], seg[i * 3], seg[i * 3 + 1], seg[i * 3 + 2] - 90.0F);
         Draw.reset();
      }
      Draw.z(z);
      super.draw(unit);
   }

   /** Hexagons spreading from the centre of the head and growing thinner, like the rings under the Elude. */
   void drawHover(Unit unit) {
      Draw.color(HOVER);
      for (int i = 0; i < HOVER_RINGS; ++i) {
         float fin = (Time.time / HOVER_PHASE + (float)i / HOVER_RINGS) % 1.0F;
         Lines.stroke((1.0F - fin) * HOVER_STROKE + 0.12F);
         Lines.poly(unit.x, unit.y, 6, HOVER_RADIUS * fin, unit.rotation);
      }
      Draw.reset();
   }

   /** The mining beam (yellow laser with a white core, see MineBeam) starts at the end of the last segment. */
   @Override
   public void drawMiningBeam(Unit unit, float px, float py) {
      chain(unit);
      int i = seg.length - 3;
      MineBeam.draw(unit, seg[i] - Mathf.cosDeg(seg[i + 2]) * LASER_BACK, seg[i + 1] - Mathf.sinDeg(seg[i + 2]) * LASER_BACK);
   }

   @Override
   public Color cellColor(Unit unit) {
      return TeamTint.cell(unit);
   }
}
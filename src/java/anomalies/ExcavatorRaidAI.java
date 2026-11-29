package anomalies;

import arc.math.Angles;
import arc.struct.IntSeq;
import arc.util.Time;
import mindustry.Vars;
import mindustry.ai.types.GroundAI;
import mindustry.entities.units.AIController;
import mindustry.gen.Building;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * The AI of an enemy (AI team) Excavator: it plans the cheapest way to the nearest enemy core ({@link DigPaths#raid}),
 * cutting terrain walls and sawing through buildings on the way, and keeping out of turret ranges, enemy unit ranges and
 * dangerous anomalies wherever a way around exists. Then it follows that way tile by tile and saws the core.
 * The way is planned again every 20 s (turrets and units move, buildings change), when it gets stuck, and when the core is gone.
 * With no core or no way at all it falls back to the plain ground AI.
 */
public class ExcavatorRaidAI extends AIController implements ExcavatorUnit.WallCutter {
   static final float REPLAN = 20.0F * 60.0F, STUCK = 8.0F * 60.0F;

   IntSeq path;
   int index;
   CoreBlock.CoreBuild core;
   Tile cutTile;
   float replanTimer, stuckTimer, lastX, lastY;
   boolean noWay;

   @Override
   public Tile cutTile() {
      return this.cutTile;
   }

   @Override
   public ExcavatorUnit.Zone zone() {
      return null;
   }

   @Override
   public void setZone(ExcavatorUnit.Zone z) {
   }

   @Override
   public AIController fallback() {
      return new GroundAI();
   }

   /** while there is no way it runs the ground AI (which bypasses updateMovement), so the next try is timed here */
   @Override
   public boolean useFallback() {
      if (this.noWay && this.unit != null && (this.replanTimer += Time.delta) > REPLAN) this.plan();
      return this.noWay;
   }

   void plan() {
      // a little random delay on the next plan, so a wave of excavators does not plan all in the same frame
      this.replanTimer = -arc.math.Mathf.random(120.0F);
      this.stuckTimer = 0.0F;
      this.cutTile = null;
      this.core = Vars.state.teams.closestEnemyCore(this.unit.x, this.unit.y, this.unit.team);
      this.path = this.core == null ? null : DigPaths.raid(this.unit, this.core);
      this.index = 0;
      this.noWay = this.path == null;
   }

   @Override
   public void updateMovement() {
      if (this.unit == null) return;
      this.replanTimer += Time.delta;
      if (this.path == null && !this.noWay || this.core == null || !this.core.isValid() || this.replanTimer > REPLAN) this.plan();
      if (this.noWay) return;

      // stuck: no tile of progress for a while (and not cutting a wall) -> plan again from here
      if (this.unit.within(this.lastX, this.lastY, Vars.tilesize)) {
         if (this.cutTile == null && (this.stuckTimer += Time.delta) > STUCK) {
            this.plan();
            return;
         }
      } else {
         this.lastX = this.unit.x;
         this.lastY = this.unit.y;
         this.stuckTimer = 0.0F;
      }

      // skip ahead to the furthest of the next few path tiles the unit already stands on or next to
      for (int k = Math.min(this.path.size - 1, this.index + 4); k > this.index; k--) {
         Tile t = DigPaths.tile(this.path.get(k));
         if (t != null && this.unit.within(t.worldx(), t.worldy(), Vars.tilesize * 0.7F)) {
            this.index = k;
            break;
         }
      }
      if (this.index >= this.path.size - 1) {
         // at the core: saw it
         this.cutTile = null;
         this.press(this.core.x, this.core.y);
         return;
      }

      Tile next = DigPaths.tile(this.path.get(this.index + 1));
      if (next == null) {
         this.plan();
         return;
      }
      Building b = next.build;
      if (ExcavatorUnit.terrainWall(next)) {
         // a wall on the way: press the saws against it, the unit's update cuts it
         this.cutTile = next;
         this.press(next.worldx(), next.worldy());
      } else if (b != null && b.team != this.unit.team && b.isValid()) {
         // an enemy building on the way (or the core): saw through it
         this.cutTile = null;
         this.press(b.x, b.y);
      } else {
         this.cutTile = null;
         this.moveTo(next, 0.0F);
         this.unit.lookAt(next.worldx(), next.worldy());
         if (this.unit.within(next.worldx(), next.worldy(), Vars.tilesize * 0.5F)) this.index++;
      }
   }

   /** turn the saws to the point, then push into it (whatever stands there stops the unit) */
   void press(float x, float y) {
      this.unit.lookAt(x, y);
      if (Angles.within(this.unit.rotation, this.unit.angleTo(x, y), 20.0F)) {
         this.moveTo(new arc.math.geom.Vec2(x, y), 0.0F);
      }
   }

   @Override
   public void updateTargeting() {
      // no guns: the saws hurt whatever they touch on their own
   }

   @Override
   public void faceTarget() {
   }
}

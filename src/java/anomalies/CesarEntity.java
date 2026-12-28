package anomalies;

import mindustry.Vars;
import mindustry.entities.EntityCollisions;
import mindustry.gen.ElevationMoveUnit;
import mindustry.gen.EntityMapping;
import mindustry.world.Tile;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * The body of the Cesar: a ground hover unit like the Elude, stopped by every wall and building except the cores of its own team.
 * It appears in the middle of its core: a usual ground unit would be stuck there and destroyed at once.
 */
public class CesarEntity extends ElevationMoveUnit {
   /** the number the game gives to this class; it is written into saves together with the name */
   static int id = -1;

   static void register() {
      if (id == -1) id = EntityMapping.register("anomalies-cesar-entity", CesarEntity::new);
   }

   @Override
   public int classId() {
      return id;
   }

   /** Mining does not turn the head to the ore, only the tail bends there (see CesarUnit.bend). */
   @Override
   public float prefRotation() {
      if (!CesarUnit.mines(this)) return super.prefRotation();
      return this.moving() ? this.vel.angle() : this.rotation;
   }

   @Override
   public EntityCollisions.SolidPred solidity() {
      return this.isFlying() ? null : this::blocked;
   }

   boolean blocked(int x, int y) {
      if (!EntityCollisions.solid(x, y)) return false;
      Tile tile = Vars.world.tile(x, y);
      return tile == null || !(tile.build instanceof CoreBlock.CoreBuild) || tile.build.team != this.team;
   }
}
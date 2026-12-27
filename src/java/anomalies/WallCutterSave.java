package anomalies;

import arc.Events;
import arc.struct.IntFloatMap;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import mindustry.Vars;
import mindustry.ai.types.CommandAI;
import mindustry.entities.units.UnitController;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.io.SaveFileReader;
import mindustry.io.SaveVersion;
import mindustry.world.Tile;

/**
 * Keeps the wall cutters (excavator, laser crusher) working after a world is loaded. The game saves every command AI as its own
 * plain CommandAI and gives the unit that one back, so without this a loaded cutter could neither go on with its wall nor take
 * new wall and zone orders. Here the unit gets its own AI back, and the jobs (wall, zone, tunnel, waiting order) and how far
 * the walls are cut are kept in a chunk of the save.
 */
public final class WallCutterSave {
   static final int VERSION = 1;
   static final byte EXCAVATOR = 1, CRUSHER = 2;

   private WallCutterSave() {
   }

   public static void init() {
      // saves made before this chunk existed: at least the AI comes back
      Events.on(EventType.SaveLoadEvent.class, e -> Groups.unit.each(u -> u.type instanceof ExcavatorUnit || u.type instanceof LaserCrusherUnit, WallCutterSave::restoreAI));

      SaveVersion.addCustomChunk("anomalies-wall-cutters", new SaveFileReader.CustomChunk() {
         @Override
         public void write(DataOutput out) throws IOException {
            WallCutterSave.write(new Writes(out));
         }

         @Override
         public void read(DataInput in) throws IOException {
            WallCutterSave.read(new Reads(in));
         }
      });
   }

   /** a plain CommandAI (the game puts it on a loaded unit) is replaced with the unit's own AI, the usual orders are kept */
   static void restoreAI(Unit unit) {
      if (unit.controller() == null || unit.controller().getClass() != CommandAI.class || Vars.net.client()) return;
      CommandAI old = (CommandAI)unit.controller();
      UnitController next = unit.type.createController(unit);
      unit.controller(next);
      if (!(next instanceof CommandAI)) return;
      CommandAI ai = (CommandAI)next;
      ai.command = old.command;
      ai.targetPos = old.targetPos;
      ai.attackTarget = old.attackTarget;
      ai.readAttackTarget = old.readAttackTarget;
      ai.commandQueue.addAll(old.commandQueue);
      ai.stances.set(old.stances);
      ai.setupLastPos();
   }

   static int pos(Tile t) {
      return t == null ? -1 : t.pos();
   }

   static Tile tile(int pos) {
      return pos == -1 ? null : Vars.world.tile(pos);
   }

   static void write(Writes w) {
      w.i(VERSION);
      w.i(ExcavatorUnit.CUT.size);
      for (IntFloatMap.Entry e : ExcavatorUnit.CUT) {
         w.i(e.key);
         w.f(e.value);
      }

      Seq<Unit> units = new Seq<>();
      for (Unit u : Groups.unit) if (u.controller() instanceof ExcavatorUnit.ExcavatorAI || u.controller() instanceof LaserCrusherAI) units.add(u);
      w.i(units.size);
      for (Unit u : units) {
         w.i(u.id);
         ExcavatorUnit.Zone z = ((ExcavatorUnit.WallCutter)u.controller()).zone();
         w.bool(z != null);
         if (z != null) {
            w.i(z.x1);
            w.i(z.y1);
            w.i(z.x2);
            w.i(z.y2);
         }
         if (u.controller() instanceof LaserCrusherAI) {
            LaserCrusherAI a = (LaserCrusherAI)u.controller();
            w.b(CRUSHER);
            w.i(pos(a.cutTile));
            w.i(pos(a.stand));
            w.i(pos(a.lastCut));
            w.bool(a.arrived);
         } else {
            ExcavatorUnit.ExcavatorAI a = (ExcavatorUnit.ExcavatorAI)u.controller();
            w.b(EXCAVATOR);
            w.i(pos(a.cutTile));
            w.i(pos(a.stand));
            w.i(pos(a.lastCut));
            w.bool(a.arrived);
            w.bool(a.waitPos != null);
            if (a.waitPos != null) {
               w.f(a.waitPos.x);
               w.f(a.waitPos.y);
               w.bool(a.waitWall);
            }
            w.i(a.tunnel == null ? 0 : a.tunnel.size);
            if (a.tunnel != null) {
               for (int i = 0; i < a.tunnel.size; i++) w.i(a.tunnel.get(i));
               w.i(pos(a.tunnelGoal));
               w.bool(a.tunnelToWall);
            }
         }
      }
   }

   static void read(Reads r) {
      if (r.i() != VERSION) return; // made by a newer version of the mod (the game skips the rest of the chunk)
      ExcavatorUnit.CUT.clear();
      for (int i = r.i(); i > 0; i--) ExcavatorUnit.CUT.put(r.i(), r.f());

      Seq<ExcavatorUnit.Zone> zones = new Seq<>();
      for (int i = r.i(); i > 0; i--) {
         Unit unit = Groups.unit.getByID(r.i());
         ExcavatorUnit.Zone zone = r.bool() ? shared(zones, r.i(), r.i(), r.i(), r.i()) : null;
         if (unit != null) restoreAI(unit);
         byte kind = r.b();
         Tile cut = tile(r.i()), stand = tile(r.i()), last = tile(r.i());
         boolean arrived = r.bool();
         if (kind == CRUSHER) {
            if (unit == null || !(unit.controller() instanceof LaserCrusherAI)) continue;
            LaserCrusherAI a = (LaserCrusherAI)unit.controller();
            a.zone = zone;
            a.cutTile = cut;
            a.stand = stand;
            a.lastCut = last;
            a.arrived = arrived;
            continue;
         }
         arc.math.geom.Vec2 wait = r.bool() ? new arc.math.geom.Vec2(r.f(), r.f()) : null;
         boolean waitWall = wait != null && r.bool();
         IntSeq tunnel = null;
         Tile goal = null;
         boolean toWall = false;
         int n = r.i();
         if (n > 0) {
            tunnel = new IntSeq(n);
            for (int k = 0; k < n; k++) tunnel.add(r.i());
            goal = tile(r.i());
            toWall = r.bool();
         }
         if (unit == null || !(unit.controller() instanceof ExcavatorUnit.ExcavatorAI)) continue;
         ExcavatorUnit.ExcavatorAI a = (ExcavatorUnit.ExcavatorAI)unit.controller();
         a.zone = zone;
         a.cutTile = cut;
         a.stand = stand;
         a.lastCut = last;
         a.arrived = arrived;
         a.waitPos = wait;
         a.waitWall = waitWall;
         a.tunnel = tunnel;
         a.tunnelGoal = goal;
         a.tunnelToWall = toWall;
      }
   }

   /** units sent to a zone together share one Zone object (the excavators compare it to find their mates) */
   static ExcavatorUnit.Zone shared(Seq<ExcavatorUnit.Zone> zones, int x1, int y1, int x2, int y2) {
      for (ExcavatorUnit.Zone z : zones) if (z.x1 == x1 && z.y1 == y1 && z.x2 == x2 && z.y2 == y2) return z;
      ExcavatorUnit.Zone z = new ExcavatorUnit.Zone(x1, y1, x2, y2);
      zones.add(z);
      return z;
   }
}
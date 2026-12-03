package anomalies;

import arc.Core;
import arc.Events;
import arc.struct.Queue;
import arc.struct.Seq;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.input.DesktopInput;
import mindustry.input.InputHandler;
import mindustry.input.MobileInput;
import mindustry.io.SaveFileReader;
import mindustry.io.SaveVersion;
import mindustry.type.ItemStack;
import mindustry.world.Block;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock;
import mindustry.world.blocks.storage.CoreBlock;

/**
 * Turrets that stand on top of other blocks. Vanilla Mindustry keeps one building per tile, so a mounted turret is not
 * a tile building: it is kept here, updated, drawn and saved (as a custom save chunk) by this class.
 * <ul>
 *    <li>Placing: the input accepts the turret over the player's own 1x1, 2x2 and 3x3 blocks (also the non-square
 *    ones) that fit fully under its 3x3 footprint, and over bare ground. A builder in range turns the plan into a
 *    turret straight away (the cost is paid at once), and the turret then assembles itself for 2 s.</li>
 *    <li>Breaking: a deconstruct order on the turret, or on a block under it, takes the turret down first (refunded
 *    like any deconstructed block); the block below stays.</li>
 * </ul>
 */
public final class TurretMounts {
   public static final Seq<MountedTurret> mounts = new Seq<>();
   public static MountPart part;
   public static MinigunTurret minigun;

   private TurretMounts() {
   }

   public static void init(MinigunTurret turret) {
      minigun = turret;
      part = new MountPart("minigun-turret-part");

      Events.on(EventType.WorldLoadBeginEvent.class, e -> mounts.clear());
      Events.on(EventType.ResetEvent.class, e -> mounts.clear());
      Events.on(EventType.ClientLoadEvent.class, e -> installInput());
      Events.run(EventType.Trigger.update, TurretMounts::update);
      Events.run(EventType.Trigger.draw, TurretMounts::draw);

      SaveVersion.addCustomChunk("anomalies-turret-mounts", new SaveFileReader.CustomChunk() {
         @Override
         public void write(DataOutput out) throws IOException {
            Writes w = new Writes(out);
            w.i(mounts.size);
            for (MountedTurret m : mounts) m.write(w);
         }

         @Override
         public void read(DataInput in) throws IOException {
            mounts.clear();
            Reads r = new Reads(in);
            int n = r.i();
            for (int i = 0; i < n; i++) mounts.add(MountedTurret.read(r, minigun));
         }
      });
   }

   // ---------------------------------------------------------------- lookup

   public static MountedTurret at(int pos) {
      for (MountedTurret m : mounts) if (m.pos() == pos) return m;
      return null;
   }

   public static MountedTurret covering(int x, int y) {
      for (MountedTurret m : mounts) if (m.covers(x, y)) return m;
      return null;
   }

   /** the blocks a turret centred on (cx, cy) would stand on */
   public static Seq<Building> hostsAt(int cx, int cy) {
      Seq<Building> out = new Seq<>();
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(cx + dx, cy + dy);
            if (t != null && t.build != null && !(t.build instanceof MountPart.MountPartBuild) && !out.contains(t.build, true)) {
               out.add(t.build);
            }
         }
      }
      return out;
   }

   /** can a turret centred on (cx, cy) go there: bare ground or own blocks that fit fully under it */
   public static boolean validMount(Team team, int cx, int cy) {
      if (Vars.world == null) return false;
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            Tile t = Vars.world.tile(cx + dx, cy + dy);
            if (t == null || covering(t.x, t.y) != null) return false;
            Building b = t.build;
            if (b == null) {
               if (!Build.validPlaceIgnoreUnits(part, team, t.x, t.y, 0, false, true)) return false;
               continue;
            }
            if (b.team != team || b instanceof CoreBlock.CoreBuild || b instanceof ConstructBlock.ConstructBuild
                  || b instanceof MountPart.MountPartBuild || b.block.size > 3) {
               return false;
            }
            int minx = b.tile.x + b.block.sizeOffset, miny = b.tile.y + b.block.sizeOffset;
            int maxx = minx + b.block.size - 1, maxy = miny + b.block.size - 1;
            if (minx < cx - 1 || miny < cy - 1 || maxx > cx + 1 || maxy > cy + 1) return false;
         }
      }
      return true;
   }

   /** the turret a deconstruct order at (x, y) goes to first */
   public static MountedTurret forBreak(int x, int y) {
      Tile t = Vars.world.tile(x, y);
      if (t == null) return null;
      if (t.build instanceof MountPart.MountPartBuild) return ((MountPart.MountPartBuild)t.build).mount();
      if (t.build != null) {
         for (MountedTurret m : mounts) if (m.hosts.contains(t.build, true)) return m;
      }
      return covering(x, y);
   }

   public static MountedTurret spawn(MinigunTurret type, Team team, int cx, int cy, float build) {
      MountedTurret m = new MountedTurret(type, team, cx, cy);
      m.build = build;
      mounts.add(m);
      m.refresh();
      return m;
   }

   // ---------------------------------------------------------------- per frame

   static void update() {
      if (!Vars.headless && Vars.control != null) installInput();
      if (!Vars.state.isGame() || Vars.state.isPaused()) return;
      handlePlans();
      for (int i = mounts.size - 1; i >= 0; i--) {
         if (i < mounts.size) mounts.get(i).update();
      }
   }

   static void draw() {
      if (mounts.isEmpty()) return;
      Core.camera.bounds(Tmp.r1);
      for (MountedTurret m : mounts) {
         if (Tmp.r1.overlaps(m.x - 20.0F, m.y - 20.0F, 40.0F, 40.0F)) m.draw();
      }
   }

   /** builders in range turn turret plans into turrets, and take turrets down before the blocks under them */
   static void handlePlans() {
      for (Unit u : Groups.unit) {
         if (!u.canBuild() || !u.updateBuilding()) continue;
         Queue<BuildPlan> q = u.plans();
         if (q.isEmpty()) continue;
         for (int i = q.size - 1; i >= 0; i--) {
            BuildPlan p = q.get(i);
            if (!u.within(p.drawx(), p.drawy(), u.type.buildRange)) continue;
            if (!p.breaking && p.block instanceof MinigunTurret) {
               q.removeIndex(i);
               MinigunTurret type = (MinigunTurret)p.block;
               if (!validMount(u.team, p.x, p.y)) continue;
               if (!pay(u.team, type)) {
                  if (u.isLocal() && !Vars.headless) {
                     Vars.ui.showInfoToast(Core.bundle.get("anomalies.mount.noresources", "Not enough resources"), 3.0F);
                  }
                  continue;
               }
               spawn(type, u.team, p.x, p.y, 0.0F);
               Fx.placeBlock.at(p.drawx(), p.drawy(), type.size);
            } else if (p.breaking) {
               MountedTurret m = forBreak(p.x, p.y);
               if (m == null || m.team != u.team) continue;
               q.removeIndex(i);
               m.deconstruct();
            }
         }
      }
   }

   static boolean pay(Team team, Block type) {
      if (Vars.state.rules.infiniteResources || team.rules().infiniteResources || Vars.state.rules.editor) return true;
      CoreBlock.CoreBuild core = team.core();
      float mult = Vars.state.rules.buildCostMultiplier;
      if (core == null || !core.items.has(type.requirements, mult)) return false;
      for (ItemStack s : type.requirements) core.items.remove(s.item, Math.round(s.amount * mult));
      return true;
   }

   // ---------------------------------------------------------------- input

   static void installInput() {
      InputHandler in = Vars.control.input;
      if (in == null) return;
      if (in.getClass() == DesktopInput.class) Vars.control.setInput(new Desktop());
      else if (in.getClass() == MobileInput.class) Vars.control.setInput(new Mobile());
   }

   static boolean placeCheck(InputHandler in, int x, int y, Block type) {
      return TurretMounts.validMount(Vars.player.team(), x, y);
   }

   static boolean breakCheck(int x, int y) {
      Tile t = Vars.world.tile(x, y);
      return t != null && t.build instanceof MountPart.MountPartBuild && t.build.team == Vars.player.team();
   }

   /** desktop input that knows turrets may stand on blocks */
   public static class Desktop extends DesktopInput {
      @Override
      public boolean validPlace(int x, int y, Block type, int rotation, BuildPlan ignore, boolean checkPlans) {
         if (type instanceof MinigunTurret) return placeCheck(this, x, y, type);
         return super.validPlace(x, y, type, rotation, ignore, checkPlans);
      }

      @Override
      public boolean validBreak(int x, int y) {
         return breakCheck(x, y) || super.validBreak(x, y);
      }
   }

   /** mobile input that knows turrets may stand on blocks */
   public static class Mobile extends MobileInput {
      @Override
      public boolean validPlace(int x, int y, Block type, int rotation, BuildPlan ignore, boolean checkPlans) {
         if (type instanceof MinigunTurret) return placeCheck(this, x, y, type);
         return super.validPlace(x, y, type, rotation, ignore, checkPlans);
      }

      @Override
      public boolean validBreak(int x, int y) {
         return breakCheck(x, y) || super.validBreak(x, y);
      }
   }
}

package anomalies;

import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.graphics.Shaders;
import mindustry.world.Block;
import mindustry.world.Tile;

/**
 * A module: a block from the build menu that is placed onto a {@link ModularWall} of the same size, like the minigun is
 * placed over blocks. It never becomes a tile building: {@link WallModules} takes its plans over, builders build it on
 * the wall step by step (items from the core as it grows), and the wall then carries it (draws it, saves it, and calls
 * {@link #onWallDestroyed} when it is destroyed). A deconstruct order on the wall takes the module off first (refunded).
 */
public class ModuleBlock extends Block {
   public static final Seq<ModuleBlock> all = new Seq<>();

   public ModuleBlock(String name) {
      super(name);
      this.solid = true;
      this.update = false;
      this.rotate = false;
      this.quickRotate = false;
      all.add(this);
   }

   /** Runs when the wall carrying the finished module is destroyed. */
   public void onWallDestroyed(Building wall) {
   }

   /** Runs every tick while the finished module is on the wall. */
   public void updateWall(ModularWall.ModularWallBuild wall) {
   }

   /** Extra drawing of the finished module (after its sprite). */
   public void drawWall(ModularWall.ModularWallBuild wall) {
   }

   /** The wall is about to take {@code amount} damage: returns what is left for the wall. */
   public float absorbDamage(ModularWall.ModularWallBuild wall, float amount) {
      return amount;
   }

   public static ModuleBlock byName(String name) {
      for (ModuleBlock m : all) if (m.name.equals(name)) return m;
      return null;
   }

   /** The modular wall of this team exactly under a plan of this module at (x, y), or null. */
   public ModularWall.ModularWallBuild wallAt(Team team, int x, int y) {
      Tile t = mindustry.Vars.world.tile(x, y);
      if (t == null || !(t.build instanceof ModularWall.ModularWallBuild)) return null;
      ModularWall.ModularWallBuild w = (ModularWall.ModularWallBuild)t.build;
      if (w.team != team || w.tile != t || w.block.size != this.size) return null;
      return w;
   }

   /** The game's placement check asks the new block if it may go over the old one: only over a modular wall of its size. */
   @Override
   public boolean canReplace(Block other) {
      return other instanceof ModularWall && other.size == this.size;
   }

   /** Only exactly over an own modular wall that has no module yet (a module being built by this very plan is fine). */
   @Override
   public boolean canPlaceOn(Tile tile, Team team, int rotation) {
      ModularWall.ModularWallBuild w = this.wallAt(team, tile.x, tile.y);
      return w != null && (w.module == null || w.module == this && w.moduleBuild < 1F);
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      super.drawPlace(x, y, rotation, valid);
      Tile t = mindustry.Vars.world.tile(x, y);
      if (t != null && t.build instanceof ModularWall.ModularWallBuild) {
         Drawf.selected(t.build, Tmp.c1.set(valid ? Pal.accent : Pal.remove).a(Mathf.absin(4F, 1F)));
      }
   }

   @Override
   public void drawPlanRegion(BuildPlan plan, arc.util.Eachable<BuildPlan> list) {
      Draw.rect(this.region, plan.drawx(), plan.drawy());
   }

   /** A module still being built: the usual build shader over its sprite. */
   public void drawConstruct(float x, float y, float progress) {
      if (Shaders.blockbuild == null) return;
      TextureRegion icon = this.region;
      float p = Math.max(progress, 0.0001F);
      Draw.draw(Layer.blockBuilding, () -> {
         Draw.color(Pal.accent, Pal.remove, 0F);
         Shaders.blockbuild.region = icon;
         Shaders.blockbuild.time = Time.time;
         Shaders.blockbuild.alpha = 1F;
         Shaders.blockbuild.progress = p;
         Draw.shader(Shaders.blockbuild);
         Draw.rect(icon, x, y);
         Draw.flush();
         Draw.shader();
         Draw.color();
      });
   }
}

package anomalies;

import arc.Core;
import arc.Events;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.input.KeyCode;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.game.EventType;
import mindustry.gen.Building;
import mindustry.input.DesktopInput;
import mindustry.input.InputHandler;
import mindustry.input.PlaceMode;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.world.blocks.liquid.LiquidRouter;
import mindustry.world.meta.BuildVisibility;

/**
 * Liquid router ("жидкостный роутер") with three modes, switched by a right click on it:
 *  0 - a plain liquid router (no arrows): takes from every side, gives to every side;
 *  1 - "arrows in" (arrows pointing out of the block): gives liquid only to its two sides, takes it only from the
 *      front and the back;
 *  2 - "arrows out" (arrows pointing into the block): takes liquid only from its two sides, gives it only to the front
 *      and the back.
 * The sides are the arrow axis: left and right as drawn, turned with the block's rotation (R when placing, or R while
 * hovering over a placed one).
 *
 * Sprites (liquid-router.aseprite): name-bottom (the dark middle), name (the frame), name-arrows-in, name-arrows-out.
 */
public class ModeLiquidRouter extends LiquidRouter {
   public static final int MODES = 3;

   public TextureRegion arrowsIn, arrowsOut;

   public ModeLiquidRouter(String name) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{
         AnomalyMod.quartzGlass, 2, Items.lead, 1}));
      this.liquidCapacity = 20.0F;
      // the dark middle of the sprite is 18 of 32 pixels: 7 pixels of frame on each side
      this.liquidPadding = 7.0F / 4.0F;
      this.underBullets = true;
      this.solid = false;
      this.rotate = true;
      this.quickRotate = true;
      this.saveConfig = true;
      this.config(Integer.class, (ModeLiquidRouterBuild b, Integer v) -> b.mode = Math.floorMod(v, MODES));
   }

   @Override
   public void load() {
      super.load();
      this.arrowsIn = Core.atlas.find(this.name + "-arrows-in");
      this.arrowsOut = Core.atlas.find(this.name + "-arrows-out");
   }

   /** conduits next to it bend into it from any side (a rotated block would only be looked at from the front) */
   @Override
   public boolean rotatedOutput(int x, int y) {
      return false;
   }

   static {
      Events.run(EventType.Trigger.update, ModeLiquidRouter::updateInput);
   }

   /** the router the right button went down on; while it is held the game must not start taking blocks apart */
   static ModeLiquidRouterBuild pressed;

   /**
    * Right click on a liquid router switches its mode. The same button also starts the "break blocks" selection, so
    * while it is held after a click on a router that selection is cancelled every frame: the router stays.
    */
   static void updateInput() {
      if (Vars.headless || Vars.control == null || !Vars.state.isGame() || Vars.player == null) {
         pressed = null;
         return;
      }
      InputHandler input = Vars.control.input;
      if (!(input instanceof DesktopInput)) return;
      DesktopInput desk = (DesktopInput)input;
      if (Core.input.keyTap(KeyCode.mouseRight) && input.block == null && !input.commandMode && !Core.scene.hasMouse()) {
         Building b = Vars.world.buildWorld(Core.input.mouseWorldX(), Core.input.mouseWorldY());
         if (b instanceof ModeLiquidRouterBuild && b.interactable(Vars.player.team())) {
            pressed = (ModeLiquidRouterBuild)b;
            pressed.configure(Math.floorMod(pressed.mode + 1, MODES));
         }
      }
      if (pressed != null) {
         if (desk.mode == PlaceMode.breaking) desk.mode = PlaceMode.none;
         desk.deleting = false;
         if (!Core.input.keyDown(KeyCode.mouseRight)) pressed = null;
      }
   }

   public class ModeLiquidRouterBuild extends LiquidRouterBuild {
      public int mode;

      /** whether that neighbour is on one of the two sides (the arrow axis) */
      boolean side(Building other) {
         int d = this.relativeToEdge(other.tile);
         return d >= 0 && (d & 1) == (this.rotation & 1);
      }

      boolean takesFrom(Building other) {
         if (this.mode == 1) return !this.side(other);
         if (this.mode == 2) return this.side(other);
         return true;
      }

      boolean givesTo(Building other) {
         if (this.mode == 1) return this.side(other);
         if (this.mode == 2) return !this.side(other);
         return true;
      }

      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         return (source == null || source == this || this.takesFrom(source)) && super.acceptLiquid(source, liquid);
      }

      @Override
      public void updateTile() {
         Liquid liquid = this.liquids.current();
         if (this.liquids.get(liquid) <= 0.0001F) return;
         // the game's dumpLiquid, but only towards the sides this mode gives to
         int dump = this.cdump;
         for (int i = 0; i < this.proximity.size; i++) {
            this.incrementDump(this.proximity.size);
            Building near = this.proximity.get((i + dump) % this.proximity.size);
            if (!this.givesTo(near)) continue;
            Building other = near.getLiquidDestination(this, liquid);
            if (other == null || !other.block.hasLiquids || other.liquids == null || !this.canDumpLiquid(other, liquid)) continue;
            if (!other.acceptLiquid(this, liquid)) continue;
            float ofract = other.liquids.get(liquid) / other.block.liquidCapacity;
            float fract = this.liquids.get(liquid) / ModeLiquidRouter.this.liquidCapacity;
            if (ofract < fract) this.transferLiquid(other, (fract - ofract) * ModeLiquidRouter.this.liquidCapacity / 2.0F, liquid);
         }
      }

      @Override
      public void draw() {
         super.draw();
         TextureRegion arrows = this.mode == 1 ? ModeLiquidRouter.this.arrowsIn : this.mode == 2 ? ModeLiquidRouter.this.arrowsOut : null;
         if (arrows != null && arrows.found()) Draw.rect(arrows, this.x, this.y, this.rotdeg());
      }

      @Override
      public Object config() {
         return this.mode;
      }

      @Override
      public byte version() {
         return 1;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.b(this.mode);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision >= 1) this.mode = Math.floorMod(read.b(), MODES);
      }
   }
}

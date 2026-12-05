package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Point2;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.core.Renderer;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Edges;
import mindustry.world.Tile;
import mindustry.world.blocks.distribution.ItemBridge;
import mindustry.world.meta.BuildVisibility;

/**
 * Quartz bridge conveyor: an item bridge that links to any other quartz bridge within a circle of 5 tiles, at any
 * angle (not only along a row or column). 15 items/second.
 */
public class QuartzBridge extends ItemBridge {
   public QuartzBridge(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartz, 1, Items.lead, 1}));
      this.range = 6;
      this.transportTime = 60.0F / 12.0F; // one item every 5 ticks = 12 items/second
      // the vanilla bridge turns power on (for the phase conveyor); this one needs none, so power nodes don't link to it
      this.hasPower = false;
      this.connectedPower = false;
      this.conductivePower = false;
      this.bridgeWidth = 6.0F;
      this.arrowSpacing = 6.0F;
      this.fadeIn = false;
      this.pulse = false;
      this.health = 70;
      this.buildType = () -> new QuartzBridgeBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bridgeRegion = Core.atlas.find(this.name + "-bridge");
      this.arrowRegion = Core.atlas.find(this.name + "-arrow");
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.topRegion = Core.atlas.find(this.name + "-top");
   }

   /** layer 1 (base with the cross) and layer 2 (the ring); the bridge strip goes between them */
   public TextureRegion baseRegion, topRegion;

   /** any tile inside the circle of radius `range` (tile centres), except the tile itself */
   @Override
   public boolean positionsValid(int x1, int y1, int x2, int y2) {
      if (x1 == x2 && y1 == y2) return false;
      int dx = x2 - x1, dy = y2 - y1;
      return dx * dx + dy * dy <= this.range * this.range;
   }

   /**
    * Its own link check (not the vanilla one): the other tile is a quartz bridge of the same team inside the circle, at any
    * angle; checkDouble: the other one does not already link back to this one.
    */
   @Override
   public boolean linkValid(Tile tile, Tile other, boolean checkDouble) {
      if (tile == null || other == null || tile == other) return false;
      if (!this.positionsValid(tile.x, tile.y, other.x, other.y)) return false;
      if (other.block() != this || !(other.build instanceof ItemBridgeBuild)) return false;
      if (tile.block() == this) {
         if (other.team() != tile.team()) return false;
      } else if (tile.block() instanceof ItemBridge) {
         return false;
      }
      return !checkDouble || ((ItemBridgeBuild)other.build).link != tile.pos();
   }

   /** direction 0..3 (right, up, left, down) closest to the line from (x1,y1) to (x2,y2) */
   static int sector(float x1, float y1, float x2, float y2) {
      return Mathf.mod(Math.round(Angles.angle(x1, y1, x2, y2) / 90.0F), 4);
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      float wx = x * Vars.tilesize + this.offset, wy = y * Vars.tilesize + this.offset;
      Drawf.dashCircle(wx, wy, this.range * Vars.tilesize, Pal.placing);
      Tile link = this.findLink(x, y);
      if (link != null) {
         Drawf.select(link.drawx(), link.drawy(), link.block().size * Vars.tilesize / 2.0F + 2.0F, Pal.place);
      }
   }

   @Override
   public void drawBridge(BuildPlan plan, float ox, float oy, float flip) {
      if (Mathf.zero(Renderer.bridgeOpacity)) return;
      Draw.alpha(Renderer.bridgeOpacity);
      Lines.stroke(this.bridgeWidth);
      Tmp.v1.set(ox, oy).sub(plan.drawx(), plan.drawy()).setLength(Vars.tilesize / 2.0F);
      Lines.line(this.bridgeRegion, plan.drawx() + Tmp.v1.x, plan.drawy() + Tmp.v1.y, ox - Tmp.v1.x, oy - Tmp.v1.y, false);
      // the arrow sprite points up
      Draw.rect(this.arrowRegion, (plan.drawx() + ox) / 2.0F, (plan.drawy() + oy) / 2.0F, Angles.angle(plan.drawx(), plan.drawy(), ox, oy) - 90.0F);
      Draw.reset();
   }

   public class QuartzBridgeBuild extends ItemBridgeBuild {
      /**
       * Tapping another quartz bridge while this one is selected: links to it at any angle inside the circle (tapping the
       * linked one again unlinks; when the other one links to this one, the link is turned around).
       */
      @Override
      public boolean onConfigureBuildTapped(Building other) {
         if (other == this) {
            this.deselect();
            return false;
         }
         if (other instanceof ItemBridgeBuild && other.block == this.block && ((ItemBridgeBuild)other).link == this.pos()) {
            this.configure(other.pos());
            other.configure(-1);
            return false;
         }
         if (other != null && QuartzBridge.this.linkValid(this.tile, other.tile)) {
            this.configure(this.link == other.pos() ? -1 : other.pos());
            return false;
         }
         return true;
      }

      @Override
      public void drawConfigure() {
         float sel = this.block.size * Vars.tilesize / 2.0F + 2.0F;
         Drawf.select(this.x, this.y, sel, Pal.accent);
         Drawf.dashCircle(this.x, this.y, QuartzBridge.this.range * Vars.tilesize, Pal.accent);
         int r = QuartzBridge.this.range;
         for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
               Tile other = this.tile.nearby(dx, dy);
               if (other == null || other.build == null || other == this.tile) continue;
               if (!QuartzBridge.this.linkValid(this.tile, other)) continue;
               boolean linked = other.pos() == this.link;
               Drawf.select(other.drawx(), other.drawy(), sel + (linked ? 0.0F : Mathf.absin(Time.time, 4.0F, 1.0F)), linked ? Pal.place : Pal.breakInvalid);
            }
         }
      }

      /** the selection overlay: like the vanilla one, but the running arrow points exactly along the link (any angle) */
      @Override
      public void drawSelect() {
         Tile out = Vars.world.tile(this.link);
         if (QuartzBridge.this.linkValid(this.tile, out)) this.drawLinkInput(out);
         for (int i = 0; i < this.incoming.size; i++) this.drawLinkInput(Vars.world.tile(this.incoming.get(i)));
         Draw.reset();
      }

      void drawLinkInput(Tile other) {
         if (other == null || !QuartzBridge.this.linkValid(this.tile, other, false)) return;
         boolean linked = other.pos() == this.link;
         float tx = this.tile.drawx(), ty = this.tile.drawy(), ox = other.drawx(), oy = other.drawy();
         Tmp.v2.trns(Angles.angle(tx, ty, ox, oy), 2.0F);
         float alpha = Math.abs((linked ? 100 : 0) - (Time.time * 2.0F) % 100.0F) / 100.0F;
         float ax = Mathf.lerp(ox, tx, alpha), ay = Mathf.lerp(oy, ty, alpha);
         // items flow from this bridge to the linked one, or from the incoming one to this
         float flow = linked ? Angles.angle(tx, ty, ox, oy) : Angles.angle(ox, oy, tx, ty);
         Draw.color(Pal.gray);
         Lines.stroke(2.5F);
         Lines.square(ox, oy, 2.0F, 45.0F);
         Lines.line(tx + Tmp.v2.x, ty + Tmp.v2.y, ox - Tmp.v2.x, oy - Tmp.v2.y);
         Draw.color(linked ? Pal.place : Pal.accent);
         Lines.stroke(1.0F);
         Lines.line(tx + Tmp.v2.x, ty + Tmp.v2.y, ox - Tmp.v2.x, oy - Tmp.v2.y);
         Lines.square(ox, oy, 2.0F, 45.0F);
         Draw.mixcol(Draw.getColor(), 1.0F);
         Draw.color();
         // the arrow sprite points up
         Draw.rect(QuartzBridge.this.arrowRegion, ax, ay, flow - 90.0F);
         Draw.mixcol();
      }

      /** layer of the bridge over open ground: above ground units (wall climbers are drawn higher still) */
      static final float HIGH = Layer.power;
      /** layer where the bridge passes a block: just under the block sprites, so the block hides it */
      static final float LOW = Layer.block - 0.1F;

      /** is the bridge hidden at this world point: a block stands there (not one of the two bridge ends) or a turret */
      boolean hidden(float px, float py, Tile end) {
         Tile t = Vars.world.tileWorld(px, py);
         if (t == null) return false;
         if (TurretMounts.covering(t.x, t.y) != null) return true;
         if (t == this.tile || t == end) return false;
         return t.build != null;
      }

      @Override
      public void draw() {
         Draw.rect(QuartzBridge.this.baseRegion, this.x, this.y);
         // the ring (layer 2) lies over the bridge strip, on both ends (every bridge draws its own ring);
         // under a turret standing on the bridge it goes down with the strip
         Draw.z(this.hidden(this.x, this.y, null) ? LOW + 0.05F : HIGH + 0.1F);
         Draw.rect(QuartzBridge.this.topRegion, this.x, this.y);
         Draw.z(Layer.block);
         Tile other = Vars.world.tile(this.link);
         if (!QuartzBridge.this.linkValid(this.tile, other) || Mathf.zero(Renderer.bridgeOpacity)) {
            Draw.reset();
            return;
         }
         float ox = other.drawx(), oy = other.drawy();
         float ang = Angles.angle(this.x, this.y, ox, oy);
         float dist = Mathf.dst(this.x, this.y, ox, oy);
         float cx = Mathf.cosDeg(ang), cy = Mathf.sinDeg(ang);
         Lines.stroke(QuartzBridge.this.bridgeWidth);

         // the strip runs centre to centre (in under the rings); it is cut into pieces: over open ground it is drawn
         // above the units, where it passes a block it goes under that block
         int steps = Math.max(1, (int)Math.ceil(dist));
         float segStart = 0.0F;
         boolean segLow = this.hidden(this.x + cx * 0.5F, this.y + cy * 0.5F, other);
         for (int i = 1; i <= steps; i++) {
            float d = Math.min(dist, i * dist / steps);
            boolean low = i == steps ? segLow : this.hidden(this.x + cx * (d + 0.5F * dist / steps), this.y + cy * (d + 0.5F * dist / steps), other);
            if (low != segLow || i == steps) {
               Draw.z(segLow ? LOW : HIGH);
               Draw.color(Color.white, Renderer.bridgeOpacity);
               Lines.line(QuartzBridge.this.bridgeRegion, this.x + cx * segStart, this.y + cy * segStart, this.x + cx * d, this.y + cy * d, false);
               segStart = d;
               segLow = low;
            }
         }

         // running arrows along the bridge, between the two blocks
         float len = dist - Vars.tilesize;
         int arrows = (int)(len / QuartzBridge.this.arrowSpacing);
         float start = (len - (arrows - 1) * QuartzBridge.this.arrowSpacing) / 2.0F + Vars.tilesize / 2.0F;
         for (int a = 0; a < arrows; a++) {
            float d = start + a * QuartzBridge.this.arrowSpacing;
            float ax = this.x + cx * d, ay = this.y + cy * d;
            Draw.z((this.hidden(ax, ay, other) ? LOW : HIGH) + 0.01F);
            Draw.color(Color.white, Mathf.absin(a - this.time / QuartzBridge.this.arrowTimeScl, QuartzBridge.this.arrowPeriod, 1.0F) * this.warmup * Renderer.bridgeOpacity);
            Draw.rect(QuartzBridge.this.arrowRegion, ax, ay, ang - 90.0F);
         }
         Draw.z(Layer.block);
         Draw.reset();
      }

      /** don't take items from the neighbour on the side the bridge goes to (works for any angle) */
      @Override
      protected boolean checkAccept(Building source, Tile other) {
         if (this.tile == null || this.linked(source)) return true;
         if (QuartzBridge.this.linkValid(this.tile, other)) {
            int rel = sector(this.x, this.y, other.drawx(), other.drawy());
            int rel2 = this.relativeTo(Edges.getFacingEdge(source, this));
            return rel != rel2;
         }
         return false;
      }

      /** the end of a chain doesn't dump back towards the side its bridges come from */
      @Override
      protected boolean checkDump(Building to) {
         Tile other = Vars.world.tile(this.link);
         int toDir = this.relativeTo(Edges.getFacingEdge(to.tile, this.tile));
         if (!QuartzBridge.this.linkValid(this.tile, other)) {
            for (int j = 0; j < this.incoming.size; j++) {
               int v = this.incoming.items[j];
               Tile in = Vars.world.tile(Point2.x(v), Point2.y(v));
               if (in != null && sector(this.x, this.y, in.drawx(), in.drawy()) == toDir) return false;
            }
            return true;
         }
         return sector(this.x, this.y, other.drawx(), other.drawy()) != toDir;
      }
   }
}

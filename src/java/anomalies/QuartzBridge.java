package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import mindustry.core.World;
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

   /** the colours of the strip sprite (quartz-bridge-conveyor-bridge.png): the rails and the see-through glass */
   static final Color RAIL = Color.valueOf("9f9993ff"), GLASS = Color.valueOf("ededed88");

   /** clipping result (x, y pairs) and scratch */
   static final float[] poly = new float[32], scratch = new float[32];

   /** clips the convex quad (in order) to the rectangle; the polygon goes to `poly`, returns its point count */
   static int clipQuad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                       float minx, float miny, float maxx, float maxy) {
      float[] in = poly, out = scratch;
      in[0] = ax; in[1] = ay; in[2] = bx; in[3] = by; in[4] = cx; in[5] = cy; in[6] = dx; in[7] = dy;
      int n = 4;
      for (int edge = 0; edge < 4 && n > 0; edge++) {
         int m = 0;
         for (int i = 0; i < n; i++) {
            float px = in[i * 2], py = in[i * 2 + 1];
            int j = (i + 1) % n;
            float qx = in[j * 2], qy = in[j * 2 + 1];
            float dp = side(edge, px, py, minx, miny, maxx, maxy), dq = side(edge, qx, qy, minx, miny, maxx, maxy);
            if (dp >= 0.0F) {
               out[m++] = px;
               out[m++] = py;
            }
            if ((dp >= 0.0F) != (dq >= 0.0F)) {
               float t = dp / (dp - dq);
               out[m++] = px + (qx - px) * t;
               out[m++] = py + (qy - py) * t;
            }
         }
         n = m / 2;
         float[] tmp = in; in = out; out = tmp;
      }
      if (in != poly) System.arraycopy(in, 0, poly, 0, n * 2);
      return n;
   }

   /** signed distance inside the given rectangle edge (>= 0 = inside) */
   static float side(int edge, float x, float y, float minx, float miny, float maxx, float maxy) {
      switch (edge) {
         case 0: return x - minx;
         case 1: return maxx - x;
         case 2: return y - miny;
         default: return maxy - y;
      }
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
      /**
       * layer where the bridge passes a turret: over the blocks and the turret's base, under its head (and under the
       * base of a turret standing on blocks, which is drawn just below the heads)
       */
      static final float LOW = Layer.turret - 1.1F;

      /** does the bridge go under a turret at this world point */
      boolean hidden(float px, float py, Tile end) {
         return this.hiddenTile(Vars.world.tileWorld(px, py), end);
      }

      /** does the bridge go under a turret on this tile (over every other block it stays on top) */
      boolean hiddenTile(Tile t, Tile end) {
         if (t == null) return false;
         if (TurretMounts.covering(t.x, t.y) != null) return true;
         return t.build != null && t.build.block instanceof mindustry.world.blocks.defense.turrets.BaseTurret;
      }

      /**
       * The strip, centre to centre (in under the rings), cut exactly along the tile borders: the pieces over open
       * ground go above the units, the pieces over a block go under that block. The strip sprite is three bands across
       * (rail, see-through glass, rail) and the same all along, so it is drawn as filled bands clipped to each tile.
       */
      void drawStrip(Tile end, float ox, float oy, float cx, float cy) {
         float w = QuartzBridge.this.bridgeWidth;
         float nx = -cy, ny = cx; // across the strip
         float ts = Vars.tilesize;
         int x0 = World.toTile(Math.min(this.x, ox) - w), x1 = World.toTile(Math.max(this.x, ox) + w);
         int y0 = World.toTile(Math.min(this.y, oy) - w), y1 = World.toTile(Math.max(this.y, oy) + w);
         float alpha = Renderer.bridgeOpacity;
         for (int tx = x0; tx <= x1; tx++) {
            for (int ty = y0; ty <= y1; ty++) {
               Tile t = Vars.world.tile(tx, ty);
               float rx0 = tx * ts - ts / 2.0F, ry0 = ty * ts - ts / 2.0F;
               Draw.z(this.hiddenTile(t, end) ? LOW : HIGH);
               for (int band = 0; band < 3; band++) {
                  // offsets across the strip of this band (sprite rows 0-3 rail, 4-19 glass, 20-23 rail; 24 rows = w)
                  float a = band == 0 ? -0.5F : band == 1 ? -0.5F + 4.0F / 24.0F : 0.5F - 4.0F / 24.0F;
                  float b = band == 0 ? -0.5F + 4.0F / 24.0F : band == 1 ? 0.5F - 4.0F / 24.0F : 0.5F;
                  a *= w;
                  b *= w;
                  int n = clipQuad(
                        this.x + nx * a, this.y + ny * a, ox + nx * a, oy + ny * a,
                        ox + nx * b, oy + ny * b, this.x + nx * b, this.y + ny * b,
                        rx0, ry0, rx0 + ts, ry0 + ts);
                  if (n < 3) continue;
                  if (band == 1) Draw.color(GLASS, GLASS.a * alpha);
                  else Draw.color(RAIL, alpha);
                  for (int i = 1; i < n - 1; i++) {
                     Fill.quad(poly[0], poly[1], poly[i * 2], poly[i * 2 + 1],
                           poly[i * 2 + 2], poly[i * 2 + 3], poly[i * 2 + 2], poly[i * 2 + 3]);
                  }
               }
            }
         }
         Draw.color();
      }

      /** what lies between the base and the ring (nothing here; the liquid bridge shows its liquid there) */
      protected void drawMiddle() {
      }

      @Override
      public void draw() {
         Draw.rect(QuartzBridge.this.baseRegion, this.x, this.y);
         // the ring (layer 2) lies over the bridge strip, on both ends (every bridge draws its own ring);
         // under a turret standing on the bridge it goes down with the strip
         float ringZ = this.hidden(this.x, this.y, null) ? LOW + 0.05F : HIGH + 0.1F;
         // the middle (the liquid of the bridge conduit) is over the strip and its arrows too, just under the ring
         Draw.z(ringZ - 0.02F);
         this.drawMiddle();
         Draw.z(ringZ);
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
         this.drawStrip(other, ox, oy, cx, cy);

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

package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.util.Time;
import arc.util.Tmp;
import arc.math.Mathf;
import arc.math.geom.Geometry;
import arc.math.geom.Point2;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.core.Renderer;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.Tile;
import mindustry.world.blocks.power.BeamNode;
import mindustry.world.blocks.power.PowerGraph;
import mindustry.world.blocks.power.PowerNode;
import mindustry.world.meta.BuildVisibility;

/** Beam node that links in 8 directions: the 4 sides and the 4 diagonals. */
public class OmniNode extends BeamNode {

   public OmniNode(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(Items.copper, 2, Items.lead, 3));
      this.size = 1;
      this.health = 90;
      this.range = 10;
      this.fogRadius = 1;
      // yellow beam; it shifts toward the darker yellow when power runs short
      this.laserColor1 = Color.valueOf("ffe94d");
      this.laserColor2 = Color.valueOf("ffb833");
      this.buildType = OmniNodeBuild::new;
   }

   @Override
   public void load() {
      super.load();
      // own pure white beam textures, so the yellow tint stays clean yellow
      this.laser = Core.atlas.find(this.name + "-beam");
      this.laserEnd = Core.atlas.find(this.name + "-beam-end");
      // the white middle of the beam strip (its rows 4..7 of 12): laid over the end piece's yellow ring, so the beam
      // runs into the white of the end piece without a cut
      int h = this.laser.height, core = Math.max(1, h / 3);
      this.laserCore = new TextureRegion(this.laser, 0, (h - core) / 2, this.laser.width, core);
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      for (int i = 0; i < 8; i++) {
         this.legRegions[i] = Core.atlas.find(this.name + "-leg" + i);
      }
   }

   /** Legs are numbered like Geometry.d8: 0 = right, 1 = up-right, 2 = up ... 7 = down-right. */
   public TextureRegion bodyRegion, laserCore;
   public TextureRegion[] legRegions = new TextureRegion[8];
   /** How far (world units, per axis) a folded leg is pulled in under the body. */
   public float legTravel = 2.0F;
   /** Ticks one leg needs to unfold, and the delay between neighbouring legs. */
   public float unfoldTime = 24.0F, legDelay = 3.0F;

   @Override
   public void init() {
      super.init();
      // diagonal beams are longer than straight ones
      this.clipSize = Math.max(this.clipSize, (this.range + 2) * Vars.tilesize * 3f);
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      for (int i = 0; i < 8; i++) {
         Point2 dir = Geometry.d8[i];
         int maxLen = this.range;
         Building dest = null;
         for (int j = 1; j <= this.range; j++) {
            Building other = Vars.world.build(x + j * dir.x, y + j * dir.y);
            if (other != null && other.isInsulated()) break;
            if (other != null && other.block.hasPower && other.block.connectedPower
                  && other.team == Vars.player.team() && !(other.block instanceof PowerNode)) {
               maxLen = j;
               dest = other;
               break;
            }
         }
         float edge = Vars.tilesize / 2f + 2f;
         Drawf.dashLine(Pal.placing,
               x * Vars.tilesize + dir.x * edge, y * Vars.tilesize + dir.y * edge,
               x * Vars.tilesize + dir.x * maxLen * Vars.tilesize, y * Vars.tilesize + dir.y * maxLen * Vars.tilesize);
         if (dest != null) {
            Drawf.square(dest.x, dest.y, dest.block.size * Vars.tilesize / 2f + 2.5f, 0f);
         }
      }
   }

   public class OmniNodeBuild extends BeamNodeBuild {
      {
         this.links = new Building[8];
         this.dests = new Tile[8];
      }

      @Override
      public void updateDirections() {
         for (int i = 0; i < 8; i++) {
            Building prev = this.links[i];
            Point2 dir = Geometry.d8[i];
            this.links[i] = null;
            this.dests[i] = null;

            // first powered block of the same team in this direction
            for (int j = 1; j <= OmniNode.this.range; j++) {
               int tx = this.tile.x + j * dir.x;
               int ty = this.tile.y + j * dir.y;
               Building other = Vars.world.build(tx, ty);
               if (other != null && other.isInsulated()) break;
               if (other != null && other.block.hasPower && other.block.connectedPower
                     && other.team == this.team && !(other.block instanceof PowerNode)) {
                  this.links[i] = other;
                  this.dests[i] = Vars.world.tile(tx, ty);
                  break;
               }
            }

            Building next = this.links[i];
            if (next == prev) continue;

            // still linked through another direction (big blocks) - keep the power link
            boolean stillLinked = false;
            if (prev != null) {
               for (int k = 0; k < 8; k++) {
                  if (this.links[k] == prev) { stillLinked = true; break; }
               }
            }

            if (prev != null && prev.isAdded() && !stillLinked) {
               this.unlink(prev);
            }

            if (next != null) {
               this.power.links.addUnique(next.pos());
               next.power.links.addUnique(this.pos());
               this.power.graph.addGraph(next.power.graph);
            }
         }
         this.dropStrayLinks();
      }

      /**
       * Power links of this node that none of its beams makes (e.g. ones the game adds itself when a block is placed in
       * line with a beam node: it only knows the 4 straight directions) are taken off, or power would keep flowing
       * through a beam that is not there. Links of plain power nodes (their lasers) stay.
       */
      void dropStrayLinks() {
         for (int k = this.power.links.size - 1; k >= 0; k--) {
            int pos = this.power.links.get(k);
            Building b = Vars.world.build(pos);
            if (b == null || b.power == null) {
               this.power.links.removeIndex(k);
               continue;
            }
            if (b.block instanceof PowerNode) continue;
            // a plain beam node with a longer range may beam to this node from further than this node reaches
            if (b instanceof BeamNodeBuild && beamsTo((BeamNodeBuild)b, this)) continue;
            boolean beamed = false;
            for (Building l : this.links) {
               if (l == b) { beamed = true; break; }
            }
            if (!beamed) this.unlink(b);
         }
      }

      /** whether the beam node `from` has a beam to `to` */
      boolean beamsTo(BeamNodeBuild from, Building to) {
         if (from.links == null) return false;
         for (Building l : from.links) if (l == to) return true;
         return false;
      }

      /**
       * Cuts the power link to `other` and splits the power graph. Every block of the old graph ends up in a live graph:
       * a block left in the old one would keep the power it last had, as that graph is no longer updated.
       */
      void unlink(Building other) {
         PowerGraph old = this.power.graph;
         Building[] members = old.all.toArray(Building.class);
         other.power.links.removeValue(this.pos());
         this.power.links.removeValue(other.pos());
         PowerGraph graph = new PowerGraph();
         graph.reflow(this);
         if (other.power.graph != graph) {
            new PowerGraph().reflow(other);
         }
         for (Building b : members) {
            if (b != null && b.isAdded() && b.power != null && b.power.graph == old) new PowerGraph().reflow(b);
         }
      }

      @Override
      public void onProximityRemoved() {
         // the same for the graph this node leaves when it is removed (its power links are cut here)
         PowerGraph old = this.power.graph;
         Building[] members = old.all.toArray(Building.class);
         super.onProximityRemoved();
         for (Building b : members) {
            if (b != null && b != this && b.isAdded() && b.power != null && b.power.graph == old) new PowerGraph().reflow(b);
         }
      }

      /** Ticks since the node was built; legs unfold one after another. Loaded nodes start unfolded. */
      public float unfoldTimer = 1000.0F;

      @Override
      public void placed() {
         super.placed();
         this.unfoldTimer = 0.0F;
      }

      @Override
      public void updateTile() {
         super.updateTile();
         if (this.unfoldTimer < 1000.0F) this.unfoldTimer += Time.delta;
      }

      @Override
      public void draw() {
         OmniNode b = OmniNode.this;
         // legs always lie under other blocks (and under conveyors)
         Draw.z(Layer.blockUnder);
         for (int i = 0; i < 8; i++) {
            float f = Mathf.clamp((this.unfoldTimer - i * b.legDelay) / b.unfoldTime);
            float fold = 1.0F - Interp.pow3Out.apply(f);
            Point2 d = Geometry.d8[i];
            Draw.rect(b.legRegions[i], this.x - d.x * b.legTravel * fold, this.y - d.y * b.legTravel * fold);
         }
         Draw.z(Layer.block);
         Draw.rect(b.bodyRegion, this.x, this.y);
         this.drawTeamTop();

         if (Mathf.zero(Renderer.laserOpacity) || this.team == Team.derelict) return;

         // the beam sprites are already coloured (yellow edge, white core): full power shows them as drawn,
         // a power shortage darkens them toward orange
         Draw.z(Layer.power);
         Draw.color(Tmp.c1.set(Color.white).lerp(OmniNode.this.laserColor2,
               Mathf.clamp((1f - this.power.graph.getSatisfaction()) * 0.86f + Mathf.absin(3f, 0.05f))));
         Draw.alpha(Renderer.laserOpacity);

         for (int i = 0; i < 8; i++) {
            Building other = this.links[i];
            Tile dest = this.dests[i];
            if (dest == null || other == null || !other.wasVisible) continue;
            if (!this.drawsBeamTo(other)) continue;

            int dst = Math.max(Math.abs(dest.x - this.tile.x), Math.abs(dest.y - this.tile.y));
            if (dst <= 1) continue; // neighbours touch, no beam needed

            Point2 dir = Geometry.d8[i];
            // straight out of this node's yellow rim; into the rim of another omni node, or to the edge of any
            // other block (with a round end piece there)
            float rim = rimOffset(dir), edge = Vars.tilesize / 2f;
            boolean toNode = other.block instanceof OmniNode;
            float end = toNode ? rim : edge;
            this.drawBeam(this.x + rim * dir.x, this.y + rim * dir.y,
                  dest.worldx() - end * dir.x, dest.worldy() - end * dir.y, !toNode);
         }
         Draw.reset();
      }

      /**
       * How far (world units, per axis) the middle of the body's yellow rim is from the node's centre in that
       * direction (omni-node-body.png, 42 px: the rim band is 12..16 px out to the sides, 10..13 px per axis on the
       * diagonals).
       */
      private float rimOffset(Point2 dir) {
         return dir.x != 0 && dir.y != 0 ? 2.9f : 3.5f;
      }

      /**
       * The beam at the sprites' own pixel size: the strip (omni-node-beam, its height is across the beam) stretched
       * from (x1, y1), the rim it comes out of, to (x2, y2). With endCap the far end is a block's tile edge: a round end
       * piece (omni-node-beam-end) sits just outside it, its round back on the edge, so the block stays uncovered.
       */
      private void drawBeam(float x1, float y1, float x2, float y2, boolean endCap) {
         OmniNode b = OmniNode.this;
         float angle = Angles.angle(x1, y1, x2, y2);
         float len = Mathf.dst(x1, y1, x2, y2);
         float ew = b.laserEnd.width * Draw.scl, eh = b.laserEnd.height * Draw.scl;
         float in = endCap ? Math.min(eh / 2f, len) : 0f;
         float ex = x2 - Angles.trnsx(angle, in), ey = y2 - Angles.trnsy(angle, in);
         float slen = len - in;
         if (slen > 0.01f) {
            Draw.rect(b.laser, (x1 + ex) / 2f, (y1 + ey) / 2f, slen, b.laser.height * Draw.scl, angle);
         }
         if (endCap) {
            Draw.rect(b.laserEnd, ex, ey, ew, eh, angle + 90f);
            // the white core goes on over the ring up to the end piece's centre: no yellow cut across the beam
            float clen = Math.min(eh / 2f + 1f, len);
            float cx = ex - Angles.trnsx(angle, clen / 2f), cy = ey - Angles.trnsy(angle, clen / 2f);
            Draw.rect(b.laserCore, cx, cy, clen, b.laserCore.height * Draw.scl, angle);
         }
      }

      /** Only one side of a pair of nodes draws the shared beam. */
      private boolean drawsBeamTo(Building other) {
         if (other.block instanceof OmniNode) return other.id > this.id;
         if (other.block instanceof BeamNode) {
            BeamNode node = (BeamNode) other.block;
            boolean aligned = other.tileX() == this.tileX() || other.tileY() == this.tileY();
            if (!aligned) return true; // a plain beam node never looks diagonally
            // the plain beam node draws it when it would by its own rule
            boolean theyDraw = (this.id > other.id && node.range >= OmniNode.this.range) || node.range > OmniNode.this.range;
            return !theyDraw;
         }
         return true;
      }
   }
}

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

/**
 * Ruby power beam (internal name omni-node, kept for old saves): a beam node that links only along the 4 diagonals (45
 * degrees). The beams come out from under its red cap. Sprites (ruby_lep.ase, power-beamruby.ase, power-beam-endruby.ase):
 * -body (under), -cap (the red cap, over the beams), -beam (the strip, 4x48: across the beam is its height), -beam-end (the
 * round end piece at a block it beams into), omni-node (the icon). The beam sprites are drawn at {@link #BEAM_SCALE} of their
 * pixel size, like the vanilla beam sprites.
 */
public class OmniNode extends BeamNode {
   /** the diagonal directions in Geometry.d8 */
   static final int[] DIRS = {1, 3, 5, 7};
   static final float BEAM_SCALE = 0.4F;

   public OmniNode(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(Items.copper, 2, AnomalyMod.ruby, 3));
      this.size = 1;
      this.health = 90;
      this.range = 10;
      this.fogRadius = 1;
      // ruby beam; it darkens toward deep red when power runs short
      this.laserColor1 = Color.valueOf("af4753");
      this.laserColor2 = Color.valueOf("7e2642");
      this.buildType = OmniNodeBuild::new;
   }

   @Override
   public void load() {
      super.load();
      this.laser = Core.atlas.find(this.name + "-beam");
      this.laserEnd = Core.atlas.find(this.name + "-beam-end");
      this.bodyRegion = Core.atlas.find(this.name + "-body");
      this.capRegion = Core.atlas.find(this.name + "-cap");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public TextureRegion bodyRegion, capRegion;

   @Override
   public void init() {
      super.init();
      // diagonal beams are longer than straight ones
      this.clipSize = Math.max(this.clipSize, (this.range + 2) * Vars.tilesize * 3f);
   }

   @Override
   public void drawPlace(int x, int y, int rotation, boolean valid) {
      for (int i : DIRS) {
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
         float edge = Vars.tilesize / 2f;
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
            // only the diagonals beam; the straight slots stay empty (an old link there is cut below)
            if (i % 2 == 0) {
               if (prev != null && prev.isAdded()) {
                  boolean stillLinked = false;
                  for (int k = 0; k < 8; k++) if (this.links[k] == prev) { stillLinked = true; break; }
                  if (!stillLinked) this.unlink(prev);
               }
               continue;
            }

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
            // a beam mirror sending its beam here (or one this node beams into: kept below)
            if (b instanceof BeamMirror.MirrorBuild && ((BeamMirror.MirrorBuild) b).target == this) continue;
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

      @Override
      public void draw() {
         OmniNode b = OmniNode.this;
         Draw.z(Layer.block);
         Draw.rect(b.bodyRegion, this.x, this.y);
         this.drawTeamTop();

         if (!Mathf.zero(Renderer.laserOpacity) && this.team != Team.derelict) {
            // the beam sprites are already coloured (ruby edge, white core): full power shows them as drawn,
            // a power shortage darkens them toward deep red
            Draw.z(Layer.power);
            Draw.color(Tmp.c1.set(Color.white).lerp(b.laserColor2,
                  Mathf.clamp((1f - this.power.graph.getSatisfaction()) * 0.86f + Mathf.absin(3f, 0.05f))));
            Draw.alpha(Renderer.laserOpacity);
            for (int i : DIRS) {
               Building other = this.links[i];
               Tile dest = this.dests[i];
               if (dest == null || other == null || !other.wasVisible) continue;
               if (!this.drawsBeamTo(other)) continue;
               int dst = Math.max(Math.abs(dest.x - this.tile.x), Math.abs(dest.y - this.tile.y));
               if (dst <= 1) continue; // corners touch, no beam needed

               Point2 dir = Geometry.d8[i];
               // from under this node's cap; under the cap of another ruby node, or to the corner of any other block
               // (with the round end piece there)
               boolean toNode = BeamMirror.beamToCentre(other);
               float edge = Vars.tilesize / 2f;
               float x2 = toNode ? dest.worldx() : dest.worldx() - edge * dir.x, y2 = toNode ? dest.worldy() : dest.worldy() - edge * dir.y;
               this.drawBeam(this.x, this.y, x2, y2, !toNode);
            }
            Draw.reset();
         }

         // the red cap over the beams' start
         Draw.z(Layer.power + 0.5f);
         Draw.rect(b.capRegion, this.x, this.y);
         Draw.z(Layer.block);
      }

      /**
       * The beam: the strip (omni-node-beam, its height is across the beam) stretched from (x1, y1) to (x2, y2). With
       * endCap the far end is a block's corner: the round end piece (omni-node-beam-end, flat side towards the node) sits
       * there with its round back on the corner, so the block stays uncovered.
       */
      private void drawBeam(float x1, float y1, float x2, float y2, boolean endCap) {
         OmniNode b = OmniNode.this;
         float s = BEAM_SCALE * Draw.scl;
         float angle = Angles.angle(x1, y1, x2, y2);
         // at a block the beam and its end piece reach a little onto the block's sprite
         if (endCap) {
            x2 += Angles.trnsx(angle, BeamMirror.END_OVERLAP);
            y2 += Angles.trnsy(angle, BeamMirror.END_OVERLAP);
         }
         float len = Mathf.dst(x1, y1, x2, y2);
         // the end piece's round back reaches 22 px past its centre
         float in = endCap ? Math.min(22f * s, len) : 0f;
         float ex = x2 - Angles.trnsx(angle, in), ey = y2 - Angles.trnsy(angle, in);
         float slen = len - in;
         // the end piece under the beam strip
         if (endCap) {
            Draw.rect(b.laserEnd, ex, ey, b.laserEnd.width * s, b.laserEnd.height * s, angle);
         }
         if (slen > 0.01f) {
            Draw.rect(b.laser, (x1 + ex) / 2f, (y1 + ey) / 2f, slen, b.laser.height * s, angle);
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

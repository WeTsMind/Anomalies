package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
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
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(Items.copper, 10, Items.lead, 5));
      this.size = 1;
      this.health = 90;
      this.range = 10;
      this.fogRadius = 1;
      // yellow beam; it shifts toward the darker yellow when power runs short
      this.laserColor1 = Color.valueOf("fff27a");
      this.laserColor2 = Color.valueOf("e8b84a");
      this.buildType = OmniNodeBuild::new;
   }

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
               prev.power.links.removeValue(this.pos());
               this.power.links.removeValue(prev.pos());
               PowerGraph graph = new PowerGraph();
               graph.reflow(this);
               if (prev.power.graph != graph) {
                  new PowerGraph().reflow(prev);
               }
            }

            if (next != null) {
               this.power.links.addUnique(next.pos());
               next.power.links.addUnique(this.pos());
               this.power.graph.addGraph(next.power.graph);
            }
         }
      }

      @Override
      public void draw() {
         Draw.z(Layer.block);
         Draw.rect(OmniNode.this.region, this.x, this.y);
         this.drawTeamTop();

         if (Mathf.zero(Renderer.laserOpacity) || this.team == Team.derelict) return;

         Draw.z(Layer.power);
         Draw.color(OmniNode.this.laserColor1, OmniNode.this.laserColor2,
               (1f - this.power.graph.getSatisfaction()) * 0.86f + Mathf.absin(3f, 0.1f));
         Draw.alpha(Renderer.laserOpacity);
         float w = OmniNode.this.laserWidth + Mathf.absin(OmniNode.this.pulseScl, OmniNode.this.pulseMag);

         for (int i = 0; i < 8; i++) {
            Building other = this.links[i];
            Tile dest = this.dests[i];
            if (dest == null || other == null || !other.wasVisible) continue;
            if (!this.drawsBeamTo(other)) continue;

            int dst = Math.max(Math.abs(dest.x - this.tile.x), Math.abs(dest.y - this.tile.y));
            if (dst <= 1) continue; // neighbours touch, no beam needed

            Point2 dir = Geometry.d8[i];
            float off = Vars.tilesize / 2f;
            Drawf.laser(OmniNode.this.laser, OmniNode.this.laserEnd,
                  this.x + off * dir.x, this.y + off * dir.y,
                  dest.worldx() - off * dir.x, dest.worldy() - off * dir.y, w);
         }
         Draw.reset();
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

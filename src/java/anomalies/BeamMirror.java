package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.core.Renderer;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Player;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.blocks.power.BeamNode;
import mindustry.world.blocks.power.PowerGraph;
import mindustry.world.blocks.power.PowerNode;
import mindustry.world.meta.BuildVisibility;

/**
 * Beam mirror: a power beam (from a ruby power beam, a beam node or another mirror) that hits it is sent on at the angle
 * set in its menu, to the first powered block on that line within {@link #range} tiles. Without an incoming beam it
 * sends nothing (and its menu does not open). The mirror bar (sprite -mirror) turns so that it reflects the incoming beam
 * into the outgoing one. Sprites (mirror_lep.ase, power-beammirror.ase, power-beam-endmirror.ase): -base, -mirror, -hub,
 * -beam, -beam-end, beam-mirror (icon).
 */
public class BeamMirror extends Block {
   /** beam sprites are drawn at this part of their pixel size, like the ruby power beam's */
   static final float BEAM_SCALE = 0.4F;
   /** how far (world units) a beam and its end piece reach onto the block they end at */
   static final float END_OVERLAP = 2F;
   /** longest chain of mirrors after a real beam; a loop of mirrors with no beam into it dies out at this depth */
   static final int MAX_DEPTH = 32;

   public int range = 10;
   public TextureRegion baseRegion, mirrorRegion, hubRegion, laser, laserEnd;
   public Color dimColor = Color.valueOf("3b5380");

   public BeamMirror(String name) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(Items.metaglass, 3, Items.lead, 2));
      this.size = 1;
      this.health = 80;
      this.solid = true;
      this.update = true;
      this.hasPower = true;
      this.connectedPower = true;
      this.configurable = true;
      this.saveConfig = true;
      this.underBullets = false;
      this.fogRadius = 1;
      this.buildType = MirrorBuild::new;
      this.config(Float.class, (MirrorBuild b, Float v) -> b.angle = Mathf.mod(v, 360f));
   }

   @Override
   public void init() {
      super.init();
      this.clipSize = Math.max(this.clipSize, (this.range + 2) * Vars.tilesize * 2.2f);
   }

   @Override
   public void load() {
      super.load();
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.mirrorRegion = Core.atlas.find(this.name + "-mirror");
      this.hubRegion = Core.atlas.find(this.name + "-hub");
      this.laser = Core.atlas.find(this.name + "-beam");
      this.laserEnd = Core.atlas.find(this.name + "-beam-end");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   /** whether this power beam block takes beams to its centre (under its cap / bar) rather than to its edge */
   static boolean beamToCentre(Building b) {
      return b.block instanceof OmniNode || b.block instanceof BeamMirror;
   }

   /** whether the beam node `from` has a beam to `to` */
   static boolean beamsTo(Building from, Building to) {
      if (from instanceof BeamNode.BeamNodeBuild) {
         Building[] links = ((BeamNode.BeamNodeBuild) from).links;
         if (links != null) for (Building l : links) if (l == to) return true;
      }
      if (from instanceof MirrorBuild) return ((MirrorBuild) from).sending() == to;
      return false;
   }

   /**
    * Draws a beam strip from (x1, y1) to (x2, y2); with endCap the round end piece sits there with its round back on
    * (x2, y2), flat side to the start.
    */
   static void drawBeam(TextureRegion laser, TextureRegion end, float x1, float y1, float x2, float y2, boolean endCap) {
      float s = BEAM_SCALE * Draw.scl;
      float angle = Angles.angle(x1, y1, x2, y2);
      // at a block the beam and its end piece reach a little onto the block's sprite
      if (endCap) {
         x2 += Angles.trnsx(angle, END_OVERLAP);
         y2 += Angles.trnsy(angle, END_OVERLAP);
      }
      float len = Mathf.dst(x1, y1, x2, y2);
      float in = endCap ? Math.min(22f * s, len) : 0f;
      float ex = x2 - Angles.trnsx(angle, in), ey = y2 - Angles.trnsy(angle, in);
      float slen = len - in;
      // the end piece under the beam strip
      if (endCap) Draw.rect(end, ex, ey, end.width * s, end.height * s, angle);
      if (slen > 0.01f) Draw.rect(laser, (x1 + ex) / 2f, (y1 + ey) / 2f, slen, laser.height * s, angle);
   }

   public class MirrorBuild extends Building {
      /** angle the beam leaves at, degrees (0 = right, counter-clockwise) */
      public float angle = 45f;
      /** current angle of the mirror bar (its light end is the sprite's right end) */
      public float barRot = 0f;
      /** where the outgoing beam ends: the first powered block on its line, or null */
      public Building target;
      /** 0 = a real beam hits this mirror, n = n mirrors after one, MAX_DEPTH = no beam */
      public int depth = MAX_DEPTH;
      /** the block whose beam hits this mirror (the nearest to a real beam), or null */
      public Building source;
      float lastAngle = Float.NaN;
      int lastChange = -1;
      float rescan;

      public boolean active() {
         return this.depth < MAX_DEPTH;
      }

      /** the block this mirror is beaming to now */
      public Building sending() {
         return this.active() ? this.target : null;
      }

      @Override
      public void updateTile() {
         // the incoming beam: a beam node beaming here, or a mirror sending here
         int best = MAX_DEPTH;
         Building src = null;
         for (int k = 0; k < this.power.links.size; k++) {
            Building b = Vars.world.build(this.power.links.get(k));
            if (b == null || b == this || b.team != this.team) continue;
            int d = MAX_DEPTH;
            if (b instanceof BeamNode.BeamNodeBuild && beamsTo(b, this)) d = 0;
            else if (b instanceof MirrorBuild && ((MirrorBuild) b).target == this && ((MirrorBuild) b).active()) d = ((MirrorBuild) b).depth + 1;
            if (d < best) { best = d; src = b; }
         }
         this.depth = Math.min(best, MAX_DEPTH);
         this.source = this.active() ? src : null;

         // the outgoing line: looked for again when the angle or the map changes, and every few ticks
         this.rescan -= Time.delta;
         if (this.rescan <= 0f || this.angle != this.lastAngle || this.lastChange != Vars.world.tileChanges) {
            this.rescan = 20f;
            this.lastAngle = this.angle;
            this.lastChange = Vars.world.tileChanges;
            Building next = this.findTarget();
            if (next != this.target) {
               this.cut(this.target);
               this.target = next;
            }
         }

         if (this.active() && this.target != null) {
            if (!this.power.links.contains(this.target.pos())) {
               this.power.links.addUnique(this.target.pos());
               this.target.power.links.addUnique(this.pos());
               this.power.graph.addGraph(this.target.power.graph);
            }
         } else if (this.target != null && this.power.links.contains(this.target.pos())) {
            this.cut(this.target);
         }

         // the bar turns to reflect the incoming beam into the outgoing one
         if (this.source != null) {
            float in = Angles.angle(this.x, this.y, this.source.x, this.source.y);
            Vec2 n = Tmp.v1.trns(in, 1f).add(Tmp.v2.trns(this.angle, 1f));
            float normal = n.len2() < 0.0001f ? this.angle + 90f : n.angle();
            float want = normal + 90f;
            // of the two ways the bar can lie, the one with its light end (the sprite's right end) towards the outgoing beam
            if (Angles.angleDist(want + 180f, this.angle) < Angles.angleDist(want, this.angle)) want += 180f;
            this.barRot = Angles.moveToward(this.barRot, want, 8f * Time.delta);
         }
      }

      /** first powered block of this team along the outgoing line, within range; null if an insulated block is first */
      Building findTarget() {
         float max = BeamMirror.this.range * Vars.tilesize;
         float dx = Angles.trnsx(this.angle, 1f), dy = Angles.trnsy(this.angle, 1f);
         for (float t = 2f; t <= max; t += 2f) {
            Building other = Vars.world.buildWorld(this.x + dx * t, this.y + dy * t);
            if (other == null || other == this) continue;
            if (other.isInsulated()) return null;
            if (other.team == this.team && other.power != null && other.block.hasPower && other.block.connectedPower
                  && !(other.block instanceof PowerNode)) {
               return other;
            }
         }
         return null;
      }

      /**
       * Cuts this mirror's power link to `other` (unless `other` beams here itself) and splits the power graph so every
       * block of the old one ends up in a live graph.
       */
      void cut(Building other) {
         if (other == null || !other.isAdded() || other.power == null) return;
         if (!this.power.links.contains(other.pos())) return;
         if (beamsTo(other, this)) return;
         PowerGraph old = this.power.graph;
         Building[] members = old.all.toArray(Building.class);
         other.power.links.removeValue(this.pos());
         this.power.links.removeValue(other.pos());
         new PowerGraph().reflow(this);
         if (other.power.graph == old) new PowerGraph().reflow(other);
         for (Building b : members) {
            if (b != null && b.isAdded() && b.power != null && b.power.graph == old) new PowerGraph().reflow(b);
         }
      }

      @Override
      public void onProximityRemoved() {
         PowerGraph old = this.power.graph;
         Building[] members = old.all.toArray(Building.class);
         super.onProximityRemoved();
         for (Building b : members) {
            if (b != null && b != this && b.isAdded() && b.power != null && b.power.graph == old) new PowerGraph().reflow(b);
         }
      }

      /** where the outgoing beam ends: the centre of a node or mirror, else the point it enters the block */
      Vec2 beamEnd(Building other, Vec2 out) {
         if (beamToCentre(other)) return out.set(other.x, other.y);
         float half = other.block.size * Vars.tilesize / 2f;
         float dx = Angles.trnsx(this.angle, 1f), dy = Angles.trnsy(this.angle, 1f);
         // ray against the block's square: the far side of the near slabs
         float tx = Math.abs(dx) < 0.0001f ? Float.NEGATIVE_INFINITY : ((dx > 0 ? other.x - half : other.x + half) - this.x) / dx;
         float ty = Math.abs(dy) < 0.0001f ? Float.NEGATIVE_INFINITY : ((dy > 0 ? other.y - half : other.y + half) - this.y) / dy;
         float t = Math.max(0f, Math.max(tx, ty));
         return out.set(this.x + dx * t, this.y + dy * t);
      }

      @Override
      public void draw() {
         BeamMirror b = BeamMirror.this;
         Draw.z(Layer.block);
         Draw.rect(b.baseRegion, this.x, this.y);

         Building out = this.sending();
         if (out != null && out.wasVisible && !Mathf.zero(Renderer.laserOpacity) && this.team != Team.derelict
               && Mathf.dst(this.x, this.y, out.x, out.y) > Vars.tilesize * 1.01f) {
            Draw.z(Layer.power);
            Draw.color(Tmp.c1.set(Color.white).lerp(b.dimColor,
                  Mathf.clamp((1f - this.power.graph.getSatisfaction()) * 0.86f + Mathf.absin(3f, 0.05f))));
            Draw.alpha(Renderer.laserOpacity);
            Vec2 end = this.beamEnd(out, Tmp.v3);
            drawBeam(b.laser, b.laserEnd, this.x, this.y, end.x, end.y, !beamToCentre(out));
            Draw.reset();
         }

         // the bar and the hub over the beams
         Draw.z(Layer.power + 0.5f);
         Draw.rect(b.mirrorRegion, this.x, this.y, this.barRot);
         // the hub (Layer 3) is hidden in mirror_lep.ase: drawn only if its sprite is there
         if (b.hubRegion.found()) {
            Draw.z(Layer.power + 0.6f);
            Draw.rect(b.hubRegion, this.x, this.y);
         }
         Draw.z(Layer.block);
      }

      @Override
      public void drawConfigure() {
         super.drawConfigure();
         this.drawAim();
      }

      @Override
      public void drawSelect() {
         super.drawSelect();
         if (this.active()) this.drawAim();
      }

      /** dashed line of the outgoing beam and a square on the block it reaches */
      void drawAim() {
         float max = BeamMirror.this.range * Vars.tilesize;
         float len = this.target != null ? Mathf.dst(this.x, this.y, this.target.x, this.target.y) : max;
         Drawf.dashLine(Pal.placing, this.x + Angles.trnsx(this.angle, Vars.tilesize / 2f), this.y + Angles.trnsy(this.angle, Vars.tilesize / 2f),
               this.x + Angles.trnsx(this.angle, len), this.y + Angles.trnsy(this.angle, len));
         if (this.target != null) Drawf.square(this.target.x, this.target.y, this.target.block.size * Vars.tilesize / 2f + 2.5f, 0f);
      }

      @Override
      public boolean shouldShowConfigure(Player player) {
         // the angle can be set only while a beam hits the mirror
         return this.active();
      }

      @Override
      public void buildConfiguration(Table table) {
         table.table(Styles.black6, t -> {
            t.margin(6f);
            t.button("-15", Styles.cleart, () -> this.configure((this.angle + 345f) % 360f)).size(40f, 36f);
            t.button("-1", Styles.cleart, () -> this.configure((this.angle + 359f) % 360f)).size(36f, 36f);
            t.slider(0f, 359f, 1f, this.angle, v -> {
               if (v != this.angle) this.configure(v);
            }).width(180f).padLeft(4f).padRight(4f).update(s -> {
               if (!s.isDragging()) s.setValue(this.angle);
            });
            t.button("+1", Styles.cleart, () -> this.configure((this.angle + 1f) % 360f)).size(36f, 36f);
            t.button("+15", Styles.cleart, () -> this.configure((this.angle + 15f) % 360f)).size(40f, 36f);
            t.label(() -> Mathf.round(this.angle) + "°").width(50f).padLeft(6f);
         });
      }

      @Override
      public Object config() {
         return this.angle;
      }

      @Override
      public byte version() {
         return 1;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.f(this.angle);
         write.f(this.barRot);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         if (revision >= 1) {
            this.angle = read.f();
            this.barRot = read.f();
         }
      }
   }
}

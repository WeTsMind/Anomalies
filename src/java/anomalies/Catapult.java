package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.entities.bullet.MassDriverBolt;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.distribution.MassDriver;
import mindustry.world.meta.BuildVisibility;

/**
 * Catapult (kotopulta.ase, kotopulta2.ase, gruz.ase): a small mass driver. Linked to another catapult within 5 tiles, it
 * gathers items, pushes a cargo box out from under its head and throws it to the other catapult, which catches it. When
 * it throws, a row of arrows shows the way to the other catapult, fading out with the distance.
 * <p>
 * Sprites: catapult-base (Layer 1), catapult (the head, Layer 2, centred like the base), catapult-cargo (the box, used
 * under the head and in flight), catapult-arrow (white, pointing right; tinted), catapult-icon.
 */
public class Catapult extends MassDriver {
   /** where the box sits, world units along the head's facing from the centre: hidden under the head, and pushed out */
   static final float CARGO_HIDDEN = -3f, CARGO_OUT = 1f;
   /** ticks the arrows stay after a throw, the gap between arrows and how fast they run (world units) */
   static final float ARROW_TIME = 70f, ARROW_GAP = 5f, ARROW_SPEED = 0.35f;
   static final Color ARROW_COLOR = Color.valueOf("ffd27e");

   public TextureRegion cargoRegion, arrowRegion;

   public Catapult(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown,
            ItemStack.with(AnomalyMod.glumite, 45, Items.lead, 30, AnomalyMod.ruby, 20));
      this.size = 2;
      this.health = 300;
      this.range = 5f * Vars.tilesize;
      this.itemCapacity = 40;
      this.minDistribute = 10;
      this.reload = 90f;
      this.rotateSpeed = 6f;
      this.translation = 2f;
      this.knockback = 1.5f;
      this.shake = 0.5f;
      this.bulletSpeed = 3f;
      this.bulletLifetime = 120f;
      this.consumePower(50f / 60f);
      this.bullet = new CargoBolt();
      this.buildType = CatapultBuild::new;
   }

   @Override
   public void load() {
      super.load();
      this.cargoRegion = Core.atlas.find(this.name + "-cargo");
      this.arrowRegion = Core.atlas.find(this.name + "-arrow");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   /** the thrown cargo: the box, turned along its flight */
   public class CargoBolt extends MassDriverBolt {
      @Override
      public void draw(Bullet b) {
         TextureRegion r = Catapult.this.cargoRegion;
         Draw.rect(r, b.x, b.y, b.rotation() - 90f);
      }
   }

   public class CatapultBuild extends MassDriverBuild {
      /** how far the box is pushed out from under the head, 0..1 */
      public float cargoOut;
      /** time left of the arrows after a throw */
      public float arrows;

      @Override
      public void updateTile() {
         super.updateTile();
         // the box comes out while the catapult gets ready to throw (it has a load and a catapult to throw to)
         boolean loaded = this.linkValid() && this.items.total() >= Catapult.this.minDistribute && this.efficiency > 0f;
         float want = loaded ? 1f - Mathf.clamp(this.reloadCounter) : 0f;
         this.cargoOut = Mathf.approachDelta(this.cargoOut, want, 0.05f);
         if (this.arrows > 0f) this.arrows -= Time.delta;
      }

      @Override
      protected void fire(MassDriverBuild target) {
         super.fire(target);
         // the box has left: it starts again from under the head
         this.cargoOut = 0f;
         this.arrows = ARROW_TIME;
      }

      @Override
      public void draw() {
         Catapult b = Catapult.this;
         Draw.rect(b.baseRegion, this.x, this.y);

         Draw.z(Layer.turret - 0.01f);
         float rot = this.rotation - 90f;
         // the head kicks back after a throw
         Tmp.v1.trns(this.rotation, -this.reloadCounter * b.translation);
         float hx = this.x + Tmp.v1.x, hy = this.y + Tmp.v1.y;
         // the box under the head, pushed forward out of it
         if (this.cargoOut > 0.001f) {
            float along = Mathf.lerp(CARGO_HIDDEN, CARGO_OUT, this.cargoOut);
            Draw.rect(b.cargoRegion, hx + Angles.trnsx(this.rotation, along), hy + Angles.trnsy(this.rotation, along), rot);
         }
         Draw.z(Layer.turret);
         Drawf.shadow(b.region, hx - b.size / 2f, hy - b.size / 2f, rot);
         Draw.rect(b.region, hx, hy, rot);

         if (this.arrows > 0f) this.drawArrows();
         Draw.reset();
      }

      /** a row of arrows from this catapult to the one it throws to, fading out with the distance and with time */
      void drawArrows() {
         Building other = Vars.world.build(this.link);
         if (other == null) return;
         Catapult b = Catapult.this;
         float angle = Angles.angle(this.x, this.y, other.x, other.y);
         float start = b.size * Vars.tilesize / 2f;
         float len = Mathf.dst(this.x, this.y, other.x, other.y) - other.block.size * Vars.tilesize / 2f;
         if (len <= start) return;
         float fade = Mathf.clamp(this.arrows / (ARROW_TIME * 0.4f));
         float shift = (Time.time * ARROW_SPEED) % ARROW_GAP;
         Draw.z(Layer.effect);
         for (float d = start + shift; d < len; d += ARROW_GAP) {
            float f = (d - start) / (len - start);
            Draw.color(ARROW_COLOR, fade * (1f - f) * Mathf.clamp((d - start) / 2f));
            Draw.rect(b.arrowRegion, this.x + Angles.trnsx(angle, d), this.y + Angles.trnsy(angle, d), angle);
         }
         Draw.color();
      }
   }
}

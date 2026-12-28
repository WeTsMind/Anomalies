package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Eachable;
import mindustry.content.Items;
import mindustry.entities.units.BuildPlan;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.payloads.PayloadConveyor;
import mindustry.world.meta.BuildVisibility;

/**
 * Big payload conveyor: a 3x3 payload conveyor that works like the vanilla one. Its rails close the sides nothing comes or
 * goes through and open at the joined ones, so belts turn and merge.
 * <p>
 * Sprites: big-payload-conveyor (the floor with the arrow) and -glow are drawn facing right and turn with the block.
 * -rails-0..15 never turn, so their light side is always at the top and left; the number says which sides are open:
 * 1 right, 2 up, 4 left, 8 down. -icon is the floor with the rails of a straight belt.
 */
public class BigPayloadConveyor extends PayloadConveyor {
   public final TextureRegion[] rails = new TextureRegion[16];
   public TextureRegion glowRegion;

   public BigPayloadConveyor(String name) {
      super(name);
      // the same per tile as the small one
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 45, Items.silicon, 20));
      this.size = 3;
      this.health = 540;
      this.payloadLimit = 3f;
      this.moveTime = 45f; // as fast as the vanilla one
      this.buildType = BigPayloadConveyorBuild::new;
   }

   @Override
   public void load() {
      super.load();
      for (int i = 0; i < this.rails.length; i++) this.rails[i] = Core.atlas.find(this.name + "-rails-" + i);
      this.glowRegion = Core.atlas.find(this.name + "-glow");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   protected TextureRegion[] icons() {
      return new TextureRegion[]{this.region, this.rails[5]};
   }

   /** a plan shows a straight belt; its rails do not turn either */
   @Override
   public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
      Draw.rect(this.region, plan.drawx(), plan.drawy(), plan.rotation * 90f);
      Draw.rect(this.rails[plan.rotation % 2 == 0 ? 5 : 10], plan.drawx(), plan.drawy());
   }

   public class BigPayloadConveyorBuild extends PayloadConveyorBuild {
      /** the open sides, as in the names of the rails */
      int open() {
         int mask = 0;
         for (int i = 0; i < 4; i++) {
            if (this.blends(i)) mask |= 1 << i;
         }
         // two belts running into each other are not joined
         if (this.next instanceof PayloadConveyorBuild && this.next.rotation == (this.rotation + 2) % 4) mask &= ~(1 << this.rotation);
         return mask;
      }

      @Override
      public void draw() {
         float rot = this.rotdeg();
         Draw.rect(BigPayloadConveyor.this.region, this.x, this.y, rot);

         // the glow, while a payload moves: like the vanilla one, it peaks halfway through the step
         if (this.item != null) {
            float glow = Math.max((0.8f - Math.abs(this.fract() - 0.5f) * 2f) / 0.8f, 0f);
            if (glow > 0.001f) {
               Draw.alpha(Mathf.clamp(glow));
               Draw.rect(BigPayloadConveyor.this.glowRegion, this.x, this.y, rot);
               Draw.color();
            }
         }

         Draw.rect(BigPayloadConveyor.this.rails[this.open()], this.x, this.y);

         Draw.z(Layer.blockOver);
         if (this.item != null) this.item.draw();
      }
   }
}

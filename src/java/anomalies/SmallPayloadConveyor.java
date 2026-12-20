package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import mindustry.content.Items;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.payloads.PayloadConveyor;
import mindustry.world.meta.BuildVisibility;

/**
 * Small payload conveyor (gruzconveyor.ase): a 2x2 payload conveyor that works like the vanilla one, for payloads up to
 * 2x2. While it moves a payload, a soft glow (Layer 3) shows over it, strongest halfway through each step.
 * <p>
 * Sprites, all turned to face right: small-payload-conveyor (the floor, Layer 2), -rails (Layer 1), -glow (Layer 3),
 * -icon (floor and rails).
 */
public class SmallPayloadConveyor extends PayloadConveyor {
   public TextureRegion railsRegion, glowRegion;

   public SmallPayloadConveyor(String name) {
      super(name);
      this.requirements(Category.units, BuildVisibility.shown, ItemStack.with(Items.lead, 20, Items.silicon, 10));
      this.size = 2;
      this.health = 240;
      this.payloadLimit = 2f;
      // the same speed in tiles as the vanilla one (3 tiles in 45 ticks)
      this.moveTime = 30f;
      this.buildType = SmallPayloadConveyorBuild::new;
   }

   @Override
   public void load() {
      super.load();
      this.railsRegion = Core.atlas.find(this.name + "-rails");
      this.glowRegion = Core.atlas.find(this.name + "-glow");
      this.topRegion = this.railsRegion;
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   protected TextureRegion[] icons() {
      return new TextureRegion[]{this.region, this.railsRegion};
   }

   public class SmallPayloadConveyorBuild extends PayloadConveyorBuild {
      @Override
      public void draw() {
         float rot = this.rotdeg();
         Draw.rect(SmallPayloadConveyor.this.region, this.x, this.y, rot);
         Draw.rect(SmallPayloadConveyor.this.railsRegion, this.x, this.y, rot);

         // the glow, while a payload moves: like the vanilla one, it peaks halfway through the step
         if (this.item != null) {
            float glow = Math.max((0.8f - Math.abs(this.fract() - 0.5f) * 2f) / 0.8f, 0f);
            if (glow > 0.001f) {
               Draw.alpha(Mathf.clamp(glow));
               Draw.rect(SmallPayloadConveyor.this.glowRegion, this.x, this.y, rot);
               Draw.color();
            }
         }

         Draw.z(Layer.blockOver);
         if (this.item != null) this.item.draw();
      }
   }
}

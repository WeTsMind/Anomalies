package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.blocks.power.ConsumeGenerator;
import mindustry.world.meta.BuildVisibility;

/**
 * Bioreactor (bioreactor.ase), 3x3: eats 10 potatoes every 3 seconds for 2000 power units/second.
 *
 * Sprite layers: name-bottom the dark floor, name-top the body with a ring-shaped gap between it and the inner core.
 * While it works green liquid fills the gap (name-liquid, a disc with swirling streaks turned round the centre) and
 * bubbles rise and pop in it; the glass glints of the body stay on top.
 */
public class Bioreactor extends ConsumeGenerator {
   /** the gap in the body, world units from the centre (sprite pixels 21.2..35.1) */
   static final float RING_IN = 5.5F, RING_OUT = 8.6F;
   static final int BUBBLES = 9;
   /** frames a bubble lives */
   static final float BUBBLE_LIFE = 50.0F;
   /** degrees per tick the flow turns at full work */
   static final float FLOW_SPEED = 0.9F;
   static final Color BUBBLE = Color.valueOf("a6e477"), BUBBLE_DARK = Color.valueOf("35742a");

   public TextureRegion bottomRegion, topRegion, liquidRegion;

   public Bioreactor(String name, Item fuel) {
      super(name);
      this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.titanium, 200, Items.silicon, 120, AnomalyMod.quartzGlass, 50, Items.beryllium, 160}));
      this.size = 3;
      this.health = 900;
      // 2000/60 is not exact in float (33.333332 * 60 = 1999.9999), so use the next float up: 33.333336 * 60 = 2000.0001 -> shown as 2000
      this.powerProduction = 33.333336F;
      this.consumeItem(fuel, 10);
      this.itemDuration = 180.0F;
      this.itemCapacity = 20;
      this.warmupSpeed = 1.0F / 90.0F;
      this.generateEffect = Fx.none;
      this.ambientSound = Sounds.loopMachine;
      this.ambientSoundVolume = 0.05F;
      this.buildType = () -> new BioreactorBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      this.topRegion = Core.atlas.find(this.name + "-top");
      this.liquidRegion = Core.atlas.find(this.name + "-liquid");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public class BioreactorBuild extends ConsumeGeneratorBuild {
      /** how far the flow has turned, degrees */
      public float flow;
      /** time that runs only while it works: drives the bubbles */
      public float boil;

      @Override
      public void updateTile() {
         super.updateTile();
         this.flow = (this.flow + Time.delta * FLOW_SPEED * this.warmup) % 360.0F;
         this.boil += Time.delta * this.warmup;
      }

      @Override
      public void draw() {
         Bioreactor b = Bioreactor.this;
         Draw.rect(b.bottomRegion, this.x, this.y);
         float a = this.warmup;
         if (a > 0.001F) {
            // the liquid turns round the centre; the body hides all of it but the ring
            Draw.alpha(a);
            Draw.rect(b.liquidRegion, this.x, this.y, -this.flow);
            // bubbles: each one grows at a random spot of the ring, drifts with the flow and pops
            for (int i = 0; i < BUBBLES; i++) {
               float t = this.boil / BUBBLE_LIFE + (float)i / BUBBLES;
               int cycle = (int)t;
               float life = t - cycle;
               long seed = this.id * 7919L + i * 131L + cycle * 31L;
               float ang = Mathf.randomSeed(seed, 0.0F, 360.0F) - this.flow;
               float rad = Mathf.randomSeed(seed + 1, RING_IN + 0.5F, RING_OUT - 0.5F);
               float size = Mathf.randomSeed(seed + 2, 0.45F, 0.8F) * Mathf.sin(life * Mathf.PI);
               float px = this.x + Mathf.cosDeg(ang) * rad, py = this.y + Mathf.sinDeg(ang) * rad;
               Draw.color(BUBBLE_DARK, a * 0.8F);
               Fill.circle(px, py, size + 0.25F);
               Draw.color(BUBBLE, a);
               Fill.circle(px, py, size);
            }
            Draw.color();
         }
         Draw.rect(b.topRegion, this.x, this.y);
         if (a > 0.001F) Drawf.light(this.x, this.y, 34.0F, BUBBLE, 0.35F * a);
         Draw.reset();
      }
   }
}

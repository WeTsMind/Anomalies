package anomalies;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.ForceProjector;
import mindustry.world.meta.BuildVisibility;

/**
 * Anomalous shield ("аномальный щит"), 2x2: a round purple force field with a radius of 8 blocks.
 * 600 shield health, regenerates 80 a second; once broken it comes back after 30 seconds. Uses 120 power a second.
 *
 * Sprites: name the body; name-top the round core in the middle (Layer 2), lit purple by how charged the shield is;
 * name-glow the same core blurred, drawn larger under it as a soft glow.
 */
public class AnomalyShield extends ForceProjector {
   public static final Color PURPLE = Color.valueOf("a571ff");
   public TextureRegion glowRegion;

   public AnomalyShield(String name) {
      super(name);
      this.requirements(Category.effect, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.silicon, 100, AnomalyMod.aquatium, 90, Items.titanium, 100}));
      this.size = 2;
      this.health = 500;
      this.radius = 8.0F * 8.0F;
      // a circle, not the vanilla hexagon
      this.sides = 64;
      this.shieldRotation = 0.0F;
      this.shieldHealth = 600.0F;
      // regeneration, units per tick: 80 a second
      this.cooldownNormal = 80.0F / 60.0F;
      // broken: the full 600 drains back in 30 seconds
      this.cooldownBrokenBase = 600.0F / (30.0F * 60.0F);
      this.consumePower(120.0F / 60.0F);
      this.buildType = () -> new AnomalyShieldBuild();
   }

   @Override
   public void load() {
      super.load();
      this.glowRegion = Core.atlas.find(this.name + "-glow");
   }

   public class AnomalyShieldBuild extends ForceBuild {
      @Override
      public void draw() {
         AnomalyShield b = AnomalyShield.this;
         Draw.rect(b.region, this.x, this.y);
         // the core glows while the shield is up, dimmer as it takes damage
         float charge = this.broken ? 0.0F : this.warmup * (1.0F - this.buildup / b.shieldHealth * 0.6F);
         if (charge > 0.001F) {
            float pulse = 0.85F + 0.15F * Mathf.absin(Time.time, 8.0F, 1.0F);
            Draw.z(Layer.blockAdditive);
            Draw.blend(Blending.additive);
            Draw.color(PURPLE, charge * pulse * 0.7F);
            Draw.rect(b.glowRegion, this.x, this.y, b.glowRegion.width / 4.0F * 1.5F, b.glowRegion.height / 4.0F * 1.5F);
            Draw.color(PURPLE, Color.white, 0.35F);
            Draw.alpha(charge * pulse);
            Draw.rect(b.topRegion, this.x, this.y);
            Draw.blend();
            Draw.reset();
            Drawf.light(this.x, this.y, 22.0F, PURPLE, 0.5F * charge);
         }
         this.drawShield();
      }

      @Override
      public void drawShield() {
         if (!this.broken) {
            float r = this.realRadius();
            if (r > 0.001F) {
               Draw.color(PURPLE, Color.white, Mathf.clamp(this.hit));
               if (Vars.renderer.animateShields) {
                  Draw.z(Layer.shields + 0.001F * this.hit);
                  Fill.poly(this.x, this.y, AnomalyShield.this.sides, r, AnomalyShield.this.shieldRotation);
               } else {
                  Draw.z(Layer.shields);
                  Lines.stroke(1.5F);
                  Draw.alpha(0.09F + Mathf.clamp(0.08F * this.hit));
                  Fill.poly(this.x, this.y, AnomalyShield.this.sides, r, AnomalyShield.this.shieldRotation);
                  Draw.alpha(1.0F);
                  Lines.poly(this.x, this.y, AnomalyShield.this.sides, r, AnomalyShield.this.shieldRotation);
               }
            }
         }
         Draw.reset();
      }
   }
}

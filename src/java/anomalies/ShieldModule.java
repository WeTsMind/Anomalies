package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.entities.Effect;
import mindustry.gen.Groups;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.meta.BuildVisibility;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * Shield module (2x2): placed onto a modular wall, it puts a square force field over the wall, a little bigger than it.
 * The field has {@link #fraction} of the wall's full health. It stops enemy bullets that fly into it and takes the
 * damage the wall would take (explosions, melee) first. After {@link #REGEN_DELAY} without hits it recharges; broken, it
 * comes back full after {@link #BROKEN_TIME}.
 */
public class ShieldModule extends ModuleBlock {
   public static final Color COLOR = Color.valueOf("af4753");
   /** shield health of the 2x2 module as a part of the wall's full health */
   static final float FRACTION = 0.5F;
   /** how far the field reaches past the wall on every side, world units */
   static final float MARGIN = 2F;
   /** ticks without hits before it recharges, and the recharge per second as a part of its full health */
   static final float REGEN_DELAY = 180F, REGEN = 0.08F;
   /** ticks until a broken shield comes back */
   static final float BROKEN_TIME = 20F * 60F;

   /** a square of light that flashes out when the field breaks or comes back */
   static final Effect squareFlash = new Effect(30F, e -> {
      float s = e.rotation;
      Draw.color(COLOR, Color.white, e.fout() * 0.5F);
      Lines.stroke(3F * e.fout());
      float h = s / 2F + 6F * e.fin();
      Lines.rect(e.x - h, e.y - h, h * 2F, h * 2F);
      Draw.reset();
   }).layer(Layer.shields + 0.1F);

   /** this module's shield health as a part of the wall's full health */
   final float fraction;

   public ShieldModule(String name) {
      this(name, 2, FRACTION, ItemStack.with(new Object[]{AnomalyMod.ruby, 100, AnomalyMod.goldNugget, 20, Items.silicon, 40}));
   }

   public ShieldModule(String name, int size, float fraction, ItemStack[] cost) {
      super(name);
      this.requirements(Category.defense, BuildVisibility.shown, cost);
      this.size = size;
      this.fraction = fraction;
   }

   float maxShield(ModularWall.ModularWallBuild w) {
      return w.maxHealth() * this.fraction;
   }

   static float half(ModularWall.ModularWallBuild w) {
      return w.block.size * Vars.tilesize / 2F + MARGIN;
   }

   static boolean broken(ModularWall.ModularWallBuild w) {
      return w.modHealth <= 0F;
   }

   @Override
   public void updateWall(ModularWall.ModularWallBuild w) {
      float max = maxShield(w);
      // just finished (or an old save): the field starts full
      if (w.modHealth < 0F && w.modCooldown <= 0F) w.modHealth = max;
      w.modHit = Math.max(w.modHit - Time.delta / 10F, 0F);
      if (w.modCooldown > 0F) w.modCooldown -= Time.delta;

      if (broken(w)) {
         if (w.modCooldown <= 0F) {
            w.modHealth = max;
            squareFlash.at(w.x, w.y, half(w) * 2F);
         }
         return;
      }
      if (w.modCooldown <= 0F && w.modHealth < max) w.modHealth = Math.min(max, w.modHealth + max * REGEN * Time.delta / 60F);

      // enemy bullets flying into the square stop at it
      float h = half(w);
      Groups.bullet.intersect(w.x - h, w.y - h, h * 2F, h * 2F, b -> {
         if (b.team == w.team || !b.type.absorbable || broken(w)) return;
         b.absorb();
         Fx.absorb.at(b);
         this.hit(w, b.damage);
      });
   }

   void hit(ModularWall.ModularWallBuild w, float amount) {
      w.modHealth -= amount;
      w.modHit = 1F;
      w.modCooldown = REGEN_DELAY;
      if (w.modHealth <= 0F) {
         w.modHealth = 0F;
         w.modCooldown = BROKEN_TIME;
         squareFlash.at(w.x, w.y, half(w) * 2F);
         Fx.shieldBreak.at(w.x, w.y, half(w), COLOR);
      }
   }

   @Override
   public float absorbDamage(ModularWall.ModularWallBuild w, float amount) {
      if (broken(w) || w.modHealth < 0F) return amount;
      float take = Math.min(amount, w.modHealth);
      this.hit(w, take);
      return amount - take;
   }

   @Override
   public void drawWall(ModularWall.ModularWallBuild w) {
      if (broken(w) || w.modHealth < 0F) return;
      float h = half(w);
      Draw.z(Layer.shields);
      Draw.color(COLOR, Color.white, Mathf.clamp(w.modHit));
      if (Vars.renderer.animateShields) {
         // the shield shader draws the edge and the shimmer itself, like the vanilla force projector
         Fill.rect(w.x, w.y, h * 2F, h * 2F);
      } else {
         Lines.stroke(1.5F);
         Draw.alpha(0.09F + Mathf.clamp(0.08F * w.modHit));
         Fill.rect(w.x, w.y, h * 2F, h * 2F);
         Draw.alpha(1F);
         Lines.rect(w.x - h, w.y - h, h * 2F, h * 2F);
      }
      Draw.reset();
   }

   @Override
   public void setStats() {
      super.setStats();
      this.stats.add(Stat.shieldHealth, this.fraction * 100F, StatUnit.percent);
      this.stats.add(Stat.cooldownTime, BROKEN_TIME / 60F, StatUnit.seconds);
   }
}

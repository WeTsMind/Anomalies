package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.Vars;
import mindustry.entities.Damage;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.meta.BuildVisibility;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

/**
 * Explosion module (2x2, 20 anti-tank explosive): placed onto a modular wall; when the wall is destroyed it deals
 * {@link #DAMAGE} to enemies within {@link #RADIUS_TILES} tiles. The blast: a white-hot flash, a shock ring running out to the
 * edge of the damage radius, a burst of sparks and fiery debris, then dark smoke rolling out and a scorch on the ground.
 */
public class ExplosionModule extends ModuleBlock {
   static final float DAMAGE = 550F;
   static final float RADIUS_TILES = 4F;
   static final Color HOT = Color.valueOf("fff4d6"), FIRE = Color.valueOf("ffb380"), RED = Color.valueOf("fb605e"),
         DARK = Color.valueOf("ae3846"), SMOKE = Color.valueOf("3a3540");

   /** the flash, the shock ring, the sparks and the debris */
   static final Effect blast = new Effect(55F, 260F, e -> {
      float r = RADIUS_TILES * Vars.tilesize;
      // flash: a white-hot ball that swells and fades quickly
      float flash = Mathf.clamp(1F - e.time / 14F);
      if (flash > 0F) {
         Draw.color(HOT, FIRE, 1F - flash);
         Draw.alpha(flash);
         Fill.circle(e.x, e.y, r * 0.55F * (0.6F + 0.4F * (1F - flash)));
      }
      // shock ring: runs out to the damage radius, thins out as it goes
      Draw.color(HOT, RED, e.fin());
      Draw.alpha(e.fout());
      Lines.stroke(5F * e.fout() + 0.5F);
      Lines.circle(e.x, e.y, r * e.finpow());
      // a fainter second ring a little behind
      Draw.color(RED, DARK, e.fin());
      Draw.alpha(e.fout() * 0.6F);
      Lines.stroke(3F * e.fout());
      Lines.circle(e.x, e.y, r * 0.7F * e.finpow());
      // sparks: thin bright streaks flying out
      Draw.color(HOT, FIRE, e.fin());
      Lines.stroke(1.6F * e.fout());
      Angles.randLenVectors(e.id, 22, r * 1.25F * e.finpow(), (x, y) ->
            Lines.lineAngle(e.x + x, e.y + y, Mathf.angle(x, y), 2F + 9F * e.fout()));
      // fiery debris: chunks that glow and shrink
      Draw.color(FIRE, DARK, e.fin());
      Angles.randLenVectors(e.id + 7, 14, r * 0.95F * e.finpow(), (x, y) ->
            Fill.square(e.x + x, e.y + y, 2.4F * e.fout() + 0.3F, 45F + e.time * 4F));
      Draw.reset();
      Drawf.light(e.x, e.y, r * 2.2F * e.fout(), FIRE, 0.9F * e.fout());
   }).layer(Layer.effect + 0.01F);

   /** dark smoke rolling out after the flash */
   static final Effect smoke = new Effect(110F, 260F, e -> {
      float r = RADIUS_TILES * Vars.tilesize;
      Draw.color(DARK, SMOKE, Mathf.clamp(e.fin() * 2F));
      Draw.alpha(0.75F * e.fslope() + 0.1F * e.fout());
      Angles.randLenVectors(e.id, 16, r * 0.25F + r * 0.75F * e.finpow(), (x, y) ->
            Fill.circle(e.x + x, e.y + y, 3F + 6F * e.fslope()));
      Draw.reset();
   }).layer(Layer.effect - 0.01F);

   public ExplosionModule(String name) {
      super(name);
      this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.antiTankExplosive, 20}));
      this.size = 2;
   }

   @Override
   public void onWallDestroyed(Building b) {
      float r = RADIUS_TILES * Vars.tilesize;
      Damage.damage(b.team, b.x, b.y, r, DAMAGE);
      blast.at(b.x, b.y);
      smoke.at(b.x, b.y);
      // a few vanilla blasts around the centre for flying fire, and a scorch mark on the ground
      for (int i = 0; i < 4; i++) {
         float a = i * 90F + Mathf.random(-30F, 30F), d = Mathf.random(r * 0.25F, r * 0.55F);
         mindustry.content.Fx.blastExplosion.at(b.x + Angles.trnsx(a, d), b.y + Angles.trnsy(a, d));
      }
      mindustry.content.Fx.massiveExplosion.at(b.x, b.y);
      Effect.scorch(b.x, b.y, 4);
      Effect.shake(7F, 30F, b.x, b.y);
      Sounds.blockExplode1.at(b.x, b.y, 0.7F, 1.2F);
   }

   @Override
   public void setStats() {
      super.setStats();
      this.stats.add(Stat.damage, DAMAGE, StatUnit.none);
      this.stats.add(Stat.range, RADIUS_TILES, StatUnit.blocks);
   }
}

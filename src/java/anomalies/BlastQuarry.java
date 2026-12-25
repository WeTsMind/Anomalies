package anomalies;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.gen.Sounds;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.ui.Bar;

/**
 * Blast quarry ("подрывной карьер"), 4x4. Every 10 seconds it sets off a blast that knocks out the ore mined over that time,
 * and a reddish shock wave runs out of it. It mines what the laser quarry mines ({@link #rates} are filled in AnomalyMod).
 * Uses power all the time and one anti-tank explosive every 4 seconds; without either the charge stops, and it also stops
 * (using nothing) while the ore of the next blast does not fit.
 *
 * Sprites from explosion_drill.ase: blast-quarry.png (base), blast-quarry-heat.png (heat, the "snowflake" of nine lights):
 * it lights up while the blast is being charged and goes out right before it.
 */
public class BlastQuarry extends ImpactQuarry {
   /** ticks one explosive lasts */
   static final float FUEL_TIME = 240.0F;
   /** explosives kept inside */
   static final int FUEL_KEPT = 10;
   /** the usual red heat of the game */
   static final Color heatColor = new Color(1.0F, 0.22F, 0.22F, 0.8F);
   static final Color waveColor = Color.valueOf("f02c2c"), waveCore = Color.valueOf("ff7a66"), fireColor = Color.valueOf("ff9a5c"), smokeColor = Color.valueOf("3a3134");

   final Item explosive;
   TextureRegion heatRegion;

   /** the blast: a flash, sparks and smoke, then the reddish shock wave running out about 7 blocks */
   public static final Effect blast = new Effect(75.0F, 180.0F, e -> {
      float flash = Mathf.clamp(1.0F - e.fin() * 3.2F);
      // smoke
      for (int i = 0; i < 14; i++) {
         float a = Mathf.randomSeed(e.id * 31L + i, 360.0F), d = Mathf.randomSeed(e.id * 47L + i, 5.0F, 22.0F) * e.finpow();
         AnomalyDraw.glow(e.x + Mathf.cosDeg(a) * d, e.y + Mathf.sinDeg(a) * d + e.fin() * 6.0F, 5.0F + e.fin() * 7.0F, smokeColor, 0.6F * e.fout() * Mathf.clamp(e.fin() * 10.0F));
      }
      Draw.blend(Blending.additive);
      // the shock wave starts a moment after the flash
      float w = Mathf.clamp((e.fin() - 0.08F) / 0.92F);
      if (w > 0.0F) {
         float rad = 6.0F + 52.0F * (1.0F - (1.0F - w) * (1.0F - w)), al = (1.0F - w) * Mathf.clamp(w * 12.0F);
         AnomalyDraw.ring(e.x, e.y, rad, 7.0F * (1.0F - 0.5F * w), waveColor, 0.75F * al);
         AnomalyDraw.ring(e.x, e.y, rad, 1.8F, waveCore, 0.8F * al);
         AnomalyDraw.ring(e.x, e.y, rad * 0.7F, 4.0F, waveColor, 0.3F * al);
      }
      // the flash and the sparks
      AnomalyDraw.glow(e.x, e.y, 12.0F + 26.0F * e.finpow(), waveColor, 0.8F * flash);
      AnomalyDraw.glow(e.x, e.y, 9.0F + 12.0F * e.finpow(), fireColor, flash);
      AnomalyDraw.glow(e.x, e.y, 7.0F, Color.white, flash * flash);
      for (int i = 0; i < 18; i++) {
         float a = Mathf.randomSeed(e.id * 13L + i, 360.0F), d = 4.0F + Mathf.randomSeed(e.id * 17L + i, 14.0F, 44.0F) * e.finpow();
         AnomalyDraw.streak(e.x + Mathf.cosDeg(a) * d, e.y + Mathf.sinDeg(a) * d, a, 7.0F * e.fout() + 1.0F, 0.9F, fireColor, e.fout());
      }
      Draw.blend();
      Drawf.light(e.x, e.y, 70.0F, waveColor, 0.8F * flash);
   }).layer(Layer.effect);

   public BlastQuarry(String name, Item explosive) {
      super(name);
      this.explosive = explosive;
      this.size = 4;
      this.health = 1300;
      this.needsFuel = false;
      this.strikeMode = false; // its own bar below
      this.itemCapacity = 80; // a blast gives up to 32 ore and only happens when all of it fits
      this.consumeItem(explosive, 1);
      this.buildType = () -> new BlastBuild();
   }

   @Override
   public void load() {
      super.load();
      this.heatRegion = Core.atlas.find(this.name + "-heat");
   }

   @Override
   boolean layered() {
      return false;
   }

   @Override
   protected TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   @Override
   public void setStats() {
      this.stats.timePeriod = FUEL_TIME; // the panel shows how many explosives a second it takes
      super.setStats();
   }

   @Override
   public void setBars() {
      super.setBars();
      this.addBar("anomalies-blast-progress", (BlastBuild b) -> new Bar(
         () -> Core.bundle.format("anomalies.quarry.blast", (int)(b.progress * 100.0F)),
         () -> Pal.accent,
         () -> b.progress));
   }

   /** how bright the snowflake is for a charge of 0..1: rises, is brightest at 80-88%, and is out when the blast comes */
   static float glowAt(float progress) {
      return progress < 0.8F ? Mathf.pow(progress / 0.8F, 1.6F) : Mathf.clamp((1.0F - progress) / 0.12F);
   }

   public class BlastBuild extends ImpactQuarry.QuarryBuild {
      /** ticks the current explosive has been used for */
      float fuelTime;
      /** 0..1, fades the snowflake when the quarry stands still */
      float warmup;

      int oreTotal() {
         return this.items.total() - this.items.get(BlastQuarry.this.explosive);
      }

      /** the ore of the next blast fits */
      boolean fits() {
         return this.oreTotal() + Mathf.ceil(this.strikeTotal) + this.ores.length <= BlastQuarry.this.itemCapacity;
      }

      @Override
      public boolean acceptItem(Building source, Item item) {
         return item == BlastQuarry.this.explosive && this.items.get(item) < FUEL_KEPT;
      }

      @Override
      public int getMaximumAccepted(Item item) {
         return FUEL_KEPT;
      }

      @Override
      public int acceptStack(Item item, int amount, mindustry.gen.Teamc source) {
         return item == BlastQuarry.this.explosive ? Math.min(amount, Math.max(FUEL_KEPT - this.items.get(item), 0)) : 0;
      }

      @Override
      public void handleItem(Building source, Item item) {
         this.items.add(item, 1);
      }

      @Override
      public void handleStack(Item item, int amount, mindustry.gen.Teamc source) {
         this.items.add(item, amount);
      }

      /** the explosive stays inside, only the ore goes out */
      @Override
      public boolean canDump(Building to, Item item) {
         return item != BlastQuarry.this.explosive;
      }

      @Override
      public boolean shouldConsume() {
         return this.ores != null && this.ores.length > 0 && (this.progress < 1.0F || this.fits());
      }

      @Override
      public void updateTile() {
         if (this.ores == null) this.countOres();
         this.dump();
         if (this.ores.length == 0) return;
         this.warmup = Mathf.approachDelta(this.warmup, this.efficiency > 0.0F ? 1.0F : 0.0F, 0.03F);
         this.progress = Math.min(1.0F, this.progress + this.edelta() / STRIKE_TIME);
         if (this.efficiency > 0.0F) {
            this.fuelTime += this.edelta();
            if (this.fuelTime >= FUEL_TIME) {
               this.fuelTime -= FUEL_TIME;
               this.consume();
            }
         }
         if (this.progress >= 1.0F && this.fits()) this.explode();
      }

      void explode() {
         this.progress = 0.0F;
         this.strikes++;
         this.lastStrike = Time.time;
         for (int k = 0; k < this.ores.length; k++) {
            float got = this.perStrike[k] + this.carry[k];
            int n = (int)(got + 0.0001F);
            this.carry[k] = got - n;
            if (n > 0) this.items.add(this.ores[k], n);
            for (int i = 0; i < 3; i++) fragments.at(this.x + Mathf.range(8.0F), this.y + Mathf.range(8.0F), 0.0F, this.ores[k].color);
         }
         blast.at(this.x, this.y);
         Sounds.explosion.at(this.x, this.y, Mathf.random(0.75F, 0.9F), 0.6F);
         Effect.shake(3.0F, 14.0F, this.x, this.y);
      }

      @Override
      public void draw() {
         Draw.rect(BlastQuarry.this.region, this.x, this.y);
         float glow = glowAt(this.progress) * this.warmup;
         if (glow > 0.01F) {
            // a light flicker once it is hot
            glow *= 1.0F - 0.12F * glow * Mathf.absin(Time.time, 3.0F, 1.0F);
            float z = Draw.z();
            Draw.z(Layer.blockAdditive);
            Draw.blend(Blending.additive);
            Draw.color(heatColor, glow);
            Draw.rect(BlastQuarry.this.heatRegion, this.x, this.y);
            Draw.blend();
            Draw.color();
            Draw.z(z);
         }
      }

      @Override
      public void drawLight() {
         super.drawLight();
         Drawf.light(this.x, this.y, 40.0F, heatColor, 0.6F * glowAt(this.progress) * this.warmup);
      }

      @Override
      public void write(Writes w) {
         super.write(w);
         w.f(this.fuelTime);
      }

      @Override
      public void read(Reads r, byte revision) {
         super.read(r, revision);
         this.fuelTime = r.f();
      }
   }
}

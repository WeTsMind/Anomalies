package anomalies;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Item;
import mindustry.world.Tile;

/**
 * Laser quarry ("лазерный карьер"), 3x3. Mines continuously (no strikes) while powered: each of the 9 tiles under it gives
 * rate / 9 items per second of its ore, so it mines every ore under it at once. Same placement rule, "Drills:" panel and
 * ore icons as the impact drills ({@link ImpactQuarry}).
 *
 * Sprites from laser_drill.ase: laser-quarry-bottom.png (Layer 1, the frame) under laser-quarry.png (Layer 2, the cross).
 * While powered a purple pulsing laser point glows over the middle; every mined item throws purple glowing sparks
 * out from under the quarry.
 */
public class LaserQuarry extends ImpactQuarry {
   static final Color laserColor = Color.valueOf("bf7dff");
   static final Color laserCore = Color.valueOf("f3e6ff");

   /** purple glowing sparks flying out in every direction from under the quarry */
   public static final Effect sparks = new Effect(45.0F, e -> {
      Draw.color(laserCore, laserColor, e.fin());
      Draw.alpha(e.fout());
      Angles.randLenVectors(e.id, 7, 6.0F + e.finpow() * 26.0F, (x, y) -> {
         Fill.circle(e.x + x, e.y + y, 0.4F + 1.0F * e.fout());
         Drawf.light(e.x + x, e.y + y, 6.0F * e.fout(), laserColor, 0.6F * e.fout());
      });
      Draw.reset();
   }).layer(Layer.blockUnder);

   public LaserQuarry(String name) {
      super(name);
      this.size = 3;
      this.needsFuel = false;
      this.strikeMode = false;
      this.itemCapacity = 20;
      this.health = 600;
      this.buildType = () -> new LaserBuild();
   }

   @Override
   boolean layered() {
      return false;
   }

   @Override
   protected arc.graphics.g2d.TextureRegion[] icons() {
      return this.bottomRegion != null && this.bottomRegion.found()
         ? new arc.graphics.g2d.TextureRegion[]{this.bottomRegion, this.region}
         : new arc.graphics.g2d.TextureRegion[]{this.region};
   }

   public class LaserBuild extends Building {
      Item[] ores;
      int[] oreTiles;
      Tile[][] oreAt;
      float[] acc;
      float warmup;

      void countOres() {
         Seq<Item> items = new Seq<>();
         Seq<Seq<Tile>> where = new Seq<>();
         this.tile.getLinkedTiles(ImpactQuarry.tmpTiles);
         for (Tile t : ImpactQuarry.tmpTiles) {
            Item i = LaserQuarry.this.oreOf(t);
            if (i == null) continue;
            int at = items.indexOf(i);
            if (at < 0) {
               items.add(i);
               where.add(Seq.with(t));
            } else {
               where.get(at).add(t);
            }
         }
         this.ores = items.toArray(Item.class);
         this.oreTiles = new int[this.ores.length];
         this.oreAt = new Tile[this.ores.length][];
         for (int k = 0; k < this.ores.length; k++) {
            this.oreTiles[k] = where.get(k).size;
            this.oreAt[k] = where.get(k).toArray(Tile.class);
         }
         this.acc = new float[this.ores.length];
      }

      /** the block was built, moved to another place (claw, payload) or got a new neighbour: look at the ore under it again,
       *  keeping the leftover fractions when the ore is the same */
      @Override
      public void onProximityUpdate() {
         super.onProximityUpdate();
         Item[] was = this.ores;
         float[] left = this.acc;
         this.countOres();
         if (was != null && left != null && java.util.Arrays.equals(was, this.ores)) this.acc = left;
      }

      /** carried: there is no ore under it until it is put down */
      @Override
      public void pickedUp() {
         super.pickedUp();
         this.ores = new Item[0];
         this.oreTiles = new int[0];
         this.acc = new float[0];
      }

      @Override
      public boolean acceptItem(Building source, Item item) {
         return false;
      }

      @Override
      public boolean shouldConsume() {
         return this.ores != null && this.ores.length > 0 && this.items.total() < LaserQuarry.this.itemCapacity;
      }

      @Override
      public void updateTile() {
         if (this.ores == null) this.countOres();
         this.dump();
         boolean working = this.ores.length > 0 && this.efficiency > 0.0F && this.items.total() < LaserQuarry.this.itemCapacity;
         this.warmup = Mathf.approachDelta(this.warmup, working ? this.efficiency : 0.0F, 0.02F);
         if (!working) return;
         float tilesTotal = LaserQuarry.this.size * LaserQuarry.this.size;
         for (int k = 0; k < this.ores.length; k++) {
            this.acc[k] += LaserQuarry.this.rates.get(this.ores[k], 0.0F) / 60.0F * this.oreTiles[k] / tilesTotal * this.edelta();
            while (this.acc[k] >= 1.0F && this.items.total() < LaserQuarry.this.itemCapacity) {
               this.acc[k] -= 1.0F;
               this.items.add(this.ores[k], 1);
               Tile t = this.oreAt[k][Mathf.random(this.oreAt[k].length - 1)];
               sparks.at(t.worldx(), t.worldy());
            }
            if (this.acc[k] > 1.0F) this.acc[k] = 1.0F; // full: don't build up a backlog
         }
      }

      /** On hover: the icons of every ore it mines, in a row from the top left corner (same as the impact drills). */
      @Override
      public void drawSelect() {
         super.drawSelect();
         if (this.ores == null) this.countOres();
         float s = mindustry.Vars.iconSmall / 4.0F;
         float dx = this.x - LaserQuarry.this.size * 8.0F / 2.0F;
         float dy = this.y + LaserQuarry.this.size * 8.0F / 2.0F;
         for (int k = 0; k < this.ores.length; k++) {
            float ix = dx + k * (s + 1.0F);
            Draw.mixcol(Color.darkGray, 1.0F);
            Draw.rect(this.ores[k].fullIcon, ix, dy - 1.0F, s, s);
            Draw.reset();
            Draw.rect(this.ores[k].fullIcon, ix, dy, s, s);
         }
      }

      @Override
      public void draw() {
         if (LaserQuarry.this.bottomRegion != null && LaserQuarry.this.bottomRegion.found()) Draw.rect(LaserQuarry.this.bottomRegion, this.x, this.y);
         Draw.rect(LaserQuarry.this.region, this.x, this.y);
         if (this.warmup > 0.001F) {
            // the laser: a plain glowing purple point in the middle, pulsing
            float pulse = Mathf.absin(Time.time, 5.0F, 1.0F);
            Draw.z(Layer.turret + 1.0F); // over the blocks, but under every unit (ground, legged/crawling and flying)
            Draw.color(laserColor, this.warmup * (0.55F + 0.35F * pulse));
            Fill.circle(this.x, this.y, (2.2F + 0.9F * pulse) * this.warmup);
            Draw.color(laserCore, this.warmup);
            Fill.circle(this.x, this.y, (1.0F + 0.4F * pulse) * this.warmup);
            Draw.reset();
            Drawf.light(this.x, this.y, (18.0F + 8.0F * pulse) * this.warmup, laserColor, 0.8F * this.warmup);
         }
      }

      @Override
      public void write(Writes w) {
         super.write(w);
         w.f(this.warmup);
      }

      @Override
      public void read(Reads r, byte revision) {
         super.read(r, revision);
         this.warmup = r.f();
      }
   }
}

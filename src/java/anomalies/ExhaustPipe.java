package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.math.Angles;
import arc.math.Mathf;
import arc.scene.ui.Label;
import arc.scene.ui.Slider;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.content.Items;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.BuildVisibility;

/**
 * Exhaust pipe ("выхлопная труба", vuhlop.ase), 1x1, rotates: takes any liquid or gas from the back and the sides and
 * only throws it out through its front, never passing it on to another block. The rate is set by clicking the block:
 * a slider from 1 to 10, each step {@link #STEP} units a second.
 *
 * The sprite points up (the opening at the top); it is turned to face the block's rotation.
 */
public class ExhaustPipe extends Block {
   /** units a second per slider step: 1..10 -> 1..10 units/s */
   public static final float STEP = 1.0F;
   public static final int MIN_LEVEL = 1, MAX_LEVEL = 10;

   /** a puff of what comes out: grows, drifts forward and fades */
   public static final Effect PUFF = new Effect(45.0F, e -> {
      Draw.color(e.color, e.fout() * 0.75F);
      float d = e.finpow() * 7.0F;
      Fill.circle(e.x + Angles.trnsx(e.rotation, d), e.y + Angles.trnsy(e.rotation, d), 0.8F + e.fin() * 2.6F);
   });

   public ExhaustPipe(String name) {
      super(name);
      this.requirements(Category.liquid, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.lead, 5, Items.copper, 5, AnomalyMod.ruby, 10}));
      this.size = 1;
      this.health = 60;
      this.solid = false;
      this.update = true;
      this.rotate = true;
      this.hasLiquids = true;
      this.outputsLiquid = false;
      this.liquidCapacity = 30.0F;
      this.configurable = true;
      this.saveConfig = true;
      this.group = BlockGroup.liquids;
      this.underBullets = true;
      this.config(Integer.class, (ExhaustBuild b, Integer v) -> b.level = Mathf.clamp(v, MIN_LEVEL, MAX_LEVEL));
      this.buildType = () -> new ExhaustBuild();
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      Draw.rect(this.region, plan.drawx(), plan.drawy(), plan.rotation * 90.0F - 90.0F);
   }

   public class ExhaustBuild extends Building {
      public int level = 5;

      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         // anything but from the front, one liquid at a time
         if (source != null && this.relativeTo(source) == this.rotation) return false;
         return this.liquids.current() == liquid || this.liquids.currentAmount() < 0.2F;
      }

      @Override
      public void updateTile() {
         Liquid l = this.liquids.current();
         float have = this.liquids.currentAmount();
         if (have <= 0.0001F) return;
         float out = Math.min(have, this.level * STEP / 60.0F * Time.delta);
         this.liquids.remove(l, out);
         // more puffs the faster it vents
         if (Mathf.chanceDelta(0.04F + 0.025F * this.level)) {
            float rot = this.rotdeg();
            PUFF.at(this.x + Angles.trnsx(rot, 3.5F) + Mathf.range(0.8F), this.y + Angles.trnsy(rot, 3.5F) + Mathf.range(0.8F),
               rot + Mathf.range(12.0F), l.color);
         }
      }

      @Override
      public void draw() {
         Draw.rect(ExhaustPipe.this.region, this.x, this.y, this.rotdeg() - 90.0F);
      }

      @Override
      public void buildConfiguration(Table table) {
         table.table(Styles.black6, t -> {
            t.defaults().pad(3.0F);
            Label label = new Label("");
            Slider slider = new Slider(MIN_LEVEL, MAX_LEVEL, 1.0F, false);
            slider.setValue(this.level);
            label.setText(this.text(this.level));
            slider.changed(() -> {
               int v = (int)slider.getValue();
               label.setText(this.text(v));
               if (v != this.level) this.configure(v);
            });
            t.add(label).width(190.0F).left().row();
            t.add(slider).width(190.0F);
         });
      }

      String text(int v) {
         return Core.bundle.format("anomalies.exhaust-rate", v, (int)(v * STEP));
      }

      @Override
      public Object config() {
         return this.level;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.b(this.level);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.level = Mathf.clamp(read.b(), MIN_LEVEL, MAX_LEVEL);
      }
   }
}

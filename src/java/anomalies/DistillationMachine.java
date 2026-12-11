package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.graphics.Drawf;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;

/**
 * Distillation machine ("перегонная машина"), 2x2: 2 carbonaceous chondrite + 10 water/second + 35 power/second
 * -> 10 synthetic fuel/second.
 *
 * Sprite layers (peregon.ase): name-bottom the dark tank (the middle tile), name-ventil the impeller in it, name-top the
 * frame with the glare. The tank fills with water as it comes in; while it works the liquid turns the colour of the fuel
 * and the impeller turns. The liquid lies over the impeller, see-through, under the frame. The impeller turns like the
 * rotors of the vanilla drills: within a quarter turn, its two positions cross-fading, so its light side stays right.
 */
public class DistillationMachine extends GenericCrafter {
   /** ticks for the liquid colour to go fully from water to fuel */
   static final float MIX_TIME = 90.0F;
   /** how much the liquid hides the impeller at most */
   static final float LIQUID_ALPHA = 0.7F;
   /** degrees a tick at full speed */
   static final float SPIN_SPEED = 4.0F;

   public final Liquid fuel;
   public TextureRegion bottomRegion, ventilRegion, topRegion;
   /** size of the round window the liquid shows in, sprite pixels (the small one: the middle tile) */
   public float windowPx = 32.0F;

   public DistillationMachine(String name, Liquid fuel) {
      this(name, fuel, false);
   }

   /**
    * big = the big distillation machine ("большая перегонная машина", 3x3, zukupsht2.ase): 10 chondrite + 20 water/second
    * + 5 slag/second + 100 power/second -> 40 synthetic fuel/second.
    */
   public DistillationMachine(String name, Liquid fuel, boolean big) {
      super(name);
      this.fuel = fuel;
      this.craftTime = 60.0F;
      this.hasItems = true;
      this.hasLiquids = true;
      this.outputsLiquid = true;
      if (big) {
         this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
            Items.silicon, 75, AnomalyMod.quartzGlass, 35, Items.titanium, 60, AnomalyMod.goldNugget, 35}));
         this.size = 3;
         this.health = 700;
         this.itemCapacity = 30;
         this.liquidCapacity = 120.0F;
         this.windowPx = 46.0F; // the window in the top sprite: pixels 25..70
         this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.chondrite, 10}));
         this.consumeLiquids(LiquidStack.with(new Object[]{Liquids.water, 20.0F / 60.0F, Liquids.slag, 5.0F / 60.0F}));
         this.hasPower = true;
         this.consumePower(100.0F / 60.0F);
         this.outputLiquid = new LiquidStack(fuel, 40.0F / 60.0F);
      } else {
         this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
            AnomalyMod.quartzGlass, 20, Items.silicon, 30, Items.titanium, 30}));
         this.size = 2;
         this.health = 300;
         this.itemCapacity = 10;
         this.liquidCapacity = 30.0F;
         this.hasPower = true;
         this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.chondrite, 2}));
         this.consumeLiquid(Liquids.water, 10.0F / 60.0F);
         this.consumePower(35.0F / 60.0F);
         this.outputLiquid = new LiquidStack(fuel, 10.0F / 60.0F);
      }
      this.ambientSound = mindustry.gen.Sounds.loopMachine;
      this.ambientSoundVolume = 0.05F;
      this.buildType = () -> new DistillationBuild();
   }

   @Override
   public void load() {
      super.load();
      this.bottomRegion = Core.atlas.find(this.name + "-bottom");
      this.ventilRegion = Core.atlas.find(this.name + "-ventil");
      this.topRegion = Core.atlas.find(this.name + "-top");
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public class DistillationBuild extends GenericCrafterBuild {
      /** 0 = the tank holds plain water, 1 = it holds fuel */
      public float mix;
      public float spin;

      @Override
      public void updateTile() {
         super.updateTile();
         Liquid f = DistillationMachine.this.fuel;
         float water = this.liquids.get(Liquids.water), fuelAmount = this.liquids.get(f);
         // working: the water turns into fuel; otherwise the colour follows what is in the tank
         float target = this.efficiency > 0.0F ? 1.0F : (water + fuelAmount > 0.01F ? fuelAmount / (water + fuelAmount) : 0.0F);
         this.mix = Mathf.approachDelta(this.mix, target, 1.0F / MIX_TIME);
         this.spin += this.warmup * SPIN_SPEED * this.edelta();
      }

      @Override
      public void draw() {
         DistillationMachine b = DistillationMachine.this;
         Draw.rect(b.bottomRegion, this.x, this.y);
         Drawf.spinSprite(b.ventilRegion, this.x, this.y, this.spin);
         float water = this.liquids.get(Liquids.water), fuelAmount = this.liquids.get(b.fuel);
         float fill = Mathf.clamp((water + fuelAmount) / b.liquidCapacity * 2.0F);
         if (fill > 0.001F) {
            // the moving liquid texture of the vanilla tanks; the tank is exactly the middle tile
            TextureRegion frame = Vars.renderer.getFluidFrames()[0][Liquids.water.getAnimationFrame()];
            Tmp.c1.set(Liquids.water.color).lerp(b.fuel.color, this.mix).a(1.0F);
            if (b.windowPx == 32.0F) Drawf.liquid(frame, this.x, this.y, fill * LIQUID_ALPHA, Tmp.c1);
            else {
               // the big window: the same texture stretched over it
               Draw.color(Tmp.c1, fill * LIQUID_ALPHA);
               Draw.rect(frame, this.x, this.y, b.windowPx / 4.0F, b.windowPx / 4.0F);
            }
            Draw.color();
         }
         Draw.rect(b.topRegion, this.x, this.y);
         Draw.reset();
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.f(this.mix);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.mix = read.f();
      }
   }

   /** the fuel's colour, the main colour of its icon (sinfuel.ase) */
   static final Color FUEL_COLOR = Color.valueOf("d9a066");
}

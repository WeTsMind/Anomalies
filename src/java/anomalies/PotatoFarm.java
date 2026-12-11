package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import mindustry.content.Items;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;

/**
 * Garden bed ("грядка"), 2x2: 20 carbon dioxide/second + 80 power/second -> 5 potatoes every 10 seconds.
 *
 * Sprite layers (potatofarm.ase), bottom to top: name-dirt, name-green (the tops of the plants), name-potato0..4 (the five
 * potatoes, cut apart), name-base (the frame), name-top (the glass). The potatoes grow with the timer: each one starts
 * small and swells about its own centre to its full size in the sprite; when the timer runs out they are harvested and
 * start small again.
 */
public class PotatoFarm extends GenericCrafter {
   /** centres of the potatoes from the sprite centre, sprite pixels (4 = 1 world unit), +y up */
   static final float[] POTATO_X = {8.0F, -8.5F, -1.0F, 8.0F, -10.0F};
   static final float[] POTATO_Y = {9.0F, 7.5F, 0.0F, -8.0F, -10.0F};
   /** size of a freshly planted potato (part of the full size) */
   static final float MIN_SCALE = 0.15F;

   public TextureRegion dirtRegion, greenRegion, baseRegion, topRegion;
   public TextureRegion[] potatoRegions = new TextureRegion[POTATO_X.length];

   public PotatoFarm(String name, Item potato, Liquid carbonDioxide) {
      super(name);
      this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
         Items.titanium, 30, Items.beryllium, 40, Items.copper, 40, AnomalyMod.quartzGlass, 30, Items.sand, 20}));
      this.size = 2;
      this.health = 250;
      this.craftTime = 600.0F; // 10 seconds
      this.itemCapacity = 10;
      this.liquidCapacity = 40.0F;
      this.hasItems = true;
      this.hasLiquids = true;
      this.hasPower = true;
      this.consumeLiquid(carbonDioxide, 20.0F / 60.0F);
      this.consumePower(80.0F / 60.0F);
      this.outputItem = new ItemStack(potato, 5);
      this.craftEffect = mindustry.content.Fx.none;
      this.buildType = () -> new PotatoFarmBuild();
   }

   @Override
   public void load() {
      super.load();
      this.dirtRegion = Core.atlas.find(this.name + "-dirt");
      this.greenRegion = Core.atlas.find(this.name + "-green");
      this.baseRegion = Core.atlas.find(this.name + "-base");
      this.topRegion = Core.atlas.find(this.name + "-top");
      for (int i = 0; i < this.potatoRegions.length; i++) this.potatoRegions[i] = Core.atlas.find(this.name + "-potato" + i);
   }

   @Override
   public TextureRegion[] icons() {
      return new TextureRegion[]{this.region};
   }

   public class PotatoFarmBuild extends GenericCrafterBuild {
      @Override
      public void draw() {
         PotatoFarm b = PotatoFarm.this;
         Draw.rect(b.dirtRegion, this.x, this.y);
         Draw.rect(b.greenRegion, this.x, this.y);
         // the potatoes grow with the timer (progress 0..1), each about its own centre
         float scale = MIN_SCALE + (1.0F - MIN_SCALE) * this.progress;
         for (int i = 0; i < b.potatoRegions.length; i++) {
            TextureRegion r = b.potatoRegions[i];
            Draw.rect(r, this.x + POTATO_X[i] / 4.0F, this.y + POTATO_Y[i] / 4.0F, r.width / 4.0F * scale, r.height / 4.0F * scale);
         }
         Draw.rect(b.baseRegion, this.x, this.y);
         Draw.rect(b.topRegion, this.x, this.y);
         Draw.reset();
      }
   }
}

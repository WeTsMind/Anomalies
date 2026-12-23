package anomalies;

import mindustry.content.Items;
import mindustry.content.UnitTypes;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.world.meta.BuildVisibility;

/**
 * Extended claw (large_claw.ase): the robo claw with a third segment, so the arm has two elbows and both bend. 3x3, reaches
 * about 6.6 tiles, carries blocks up to 3x3, units up to tier 2 and 45 items. Positions are the pixels of the 96x285 canvas:
 * the shoulder at (48, 235), the elbows (the diamonds on the segments) at y 145 and 83.
 */
public class ExtendedClaw extends RoboClaw {
   public ExtendedClaw(String name) {
      super(name);
      this.requirements(Category.distribution, BuildVisibility.shown,
            ItemStack.with(Items.silicon, 50, AnomalyMod.ruby, 50, Items.metaglass, 20, AnomalyMod.glumite, 40));
      this.size = 3;
      this.health = 900;
      this.maxBlockSize = 3;
      this.itemCarry = 45;
      this.extendSpeed = 1.5f;
      this.bendTime = 26f;
      this.pivotX = 48f;
      this.joints = new float[]{235f, 145f, 83f};
      this.gripY = 22f;
      this.hingeX = 8f;
      this.hingeY = 39f;
      this.gripMin = 56f;
      this.parts = new Part[]{
            new Part("circle-outline", 18, 205, 60, 60, 0, 0),
            new Part("segment1-outline", 25, 124, 46, 132, 1, 0),
            new Part("segment2-outline", 28, 67, 40, 98, 2, 0),
            new Part("segment3-outline", 32, 26, 32, 73, 3, 0),
            new Part("claw-left-outline", 17, 2, 31, 46, 3, -1),
            new Part("claw-right-outline", 48, 2, 31, 46, 3, 1),
            new Part("segment1", 28, 127, 40, 126, 1, 0),
            new Part("circle", 21, 208, 54, 54, 0, 0),
            new Part("segment2", 31, 70, 34, 92, 2, 0),
            new Part("claw-left", 20, 5, 26, 40, 3, -1),
            new Part("claw-right", 50, 5, 26, 40, 3, 1),
            new Part("segment3", 35, 29, 26, 67, 3, 0),
      };
      this.arm();
   }

   @Override
   public void init() {
      super.init();
      // tier 1 is added by the robo claw; tier 2, vanilla and the mod's own
      this.carriableUnits.addAll(UnitTypes.mace, UnitTypes.pulsar, UnitTypes.atrax, UnitTypes.horizon, UnitTypes.poly,
            UnitTypes.minke, UnitTypes.oxynoe, UnitTypes.locus, UnitTypes.cleroi, UnitTypes.avert);
      UnitType[] own = {AnomalyModGolden.alloy, AnomalyModFixed.geranium, AnomalyModFixed.gvozdika};
      for (UnitType u : own) {
         if (u != null) this.carriableUnits.add(u);
      }
   }
}
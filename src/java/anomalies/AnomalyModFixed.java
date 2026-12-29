package anomalies;

import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.ctype.ContentType;
import mindustry.type.ItemStack;
import mindustry.ctype.MappableContent;
import mindustry.type.UnitType;
import mindustry.world.Block;

public class AnomalyModFixed extends AnomalyModGolden {
   public static UnitType seraph;
   public static UnitType ophan;
   public static UnitType arux;
   public static UnitType crocus;
   public static UnitType geranium;
   public static UnitType nestor;
   public static UnitType lavanda;
   public static UnitType gvozdika;
   public static UnitType fialka;
   public static UnitType excavator;
   public static UnitType laserCrusher;
   public static UnitType test01;
   public static Block demolisher;
   public static Block cutter;
   public static Block flinger;
   public static Block destroyer;
   public static Block smasher;
   public static Block mineTurret;
   public static Block bigPayloadConveyor;
   public static Block glumiteConveyor;
   public static GroundConstructor groundConstructor;
   public static AirConstructor airConstructor;
   public static UnitUpgrader unitUpgrader;
   public static UnitUpgraderT3 unitUpgraderT3;
   public static Block empTower;
   public static Block goldWall;
   public static OphanCore ophanCore;
   public static SeraphCore seraphCore;
   public static UnitType cesar;
   public static CesarCore cesarCore;
   public static Block laserBlock;
   public static Block dataBlock;
   public static Block decryptor;
   public static Block absorber;

   public void loadContent() {
      super.loadContent();

      try {
         seraph = new SeraphUnit("seraph");
         seraphCore = new SeraphCore("seraph-core");
         seraphCore.unitType = seraph;
      } catch (Throwable var1) {
         Log.err(var1);
      }

      try {
         laserBlock = new LaserBlock("laser-block");
      } catch (Throwable var2) {
         Log.err(var2);
      }

      try {
         dataBlock = new DataBlock("data-block");
         decryptor = new DecryptorBlock("decryptor");
      } catch (Throwable var3) {
         Log.err(var3);
      }

      try {
         absorber = new AnomalyAbsorber("anomaly-absorber");
      } catch (Throwable var7) {
         Log.err(var7);
      }

      try {
         ophan = new OphanUnit("ophan");
         ophanCore = new OphanCore("ophan-core");
         ophanCore.unitType = ophan;
      } catch (Throwable var5) {
         Log.err(var5);
      }

      try {
         arux = new ArUxUnit("arux");
      } catch (Throwable var6) {
         Log.err(var6);
      }

      try {
         crocus = new CrocusUnit("crocus");
      } catch (Throwable var8) {
         Log.err(var8);
      }

      try {
         demolisher = new DemolisherTurret("demolisher");
      } catch (Throwable var11) {
         Log.err(var11);
      }

      try {
         cutter = new CutterTurret("cutter");
      } catch (Throwable var12) {
         Log.err(var12);
      }

      try {
         flinger = new FlingerTurret("flinger");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         destroyer = new DestroyerTurret("destroyer");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         smasher = new SmasherTurret("smasher");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         mineTurret = new MineTurret("mine-turret");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         bigPayloadConveyor = new BigPayloadConveyor("big-payload-conveyor");
         groundConstructor = new GroundConstructor("ground-constructor");
         airConstructor = new AirConstructor("air-constructor");
         unitUpgrader = new UnitUpgrader("unit-upgrader");
         unitUpgraderT3 = new UnitUpgraderT3("unit-upgrader-t3");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         glumiteConveyor = new GlumiteConveyor("glumite-conveyor");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         empTower = new EmpTower("emp-tower");
      } catch (Throwable var13) {
         Log.err(var13);
      }

      try {
         goldWall = new GoldWall("gold-wall");
      } catch (Throwable var14) {
         Log.err(var14);
      }

      try {
         geranium = new GeraniumUnit("geranium");
      } catch (Throwable var10) {
         Log.err(var10);
      }

      try {
         nestor = new NestorUnit("nestor");
      } catch (Throwable var15) {
         Log.err(var15);
      }

      try {
         lavanda = new LavandaUnit("lavanda");
      } catch (Throwable var16) {
         Log.err(var16);
      }

      try {
         gvozdika = new GvozdikaUnit("gvozdika");
      } catch (Throwable var18) {
         Log.err(var18);
      }

      try {
         fialka = new FialkaUnit("fialka");
      } catch (Throwable var19) {
         Log.err(var19);
      }

      try {
         excavator = new ExcavatorUnit("excavator");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         laserCrusher = new LaserCrusherUnit("laser-crusher");
      } catch (Throwable e) {
         Log.err(e);
      }

      try {
         test01 = new Test01Unit("test01");
      } catch (Throwable var17) {
         Log.err(var17);
      }

      try {
         cesar = new CesarUnit("cesar");
         cesarCore = new CesarCore("cesar-core");
         cesarCore.unitType = cesar;
      } catch (Throwable e) {
         Log.err(e);
      }

   }

   public void init() {
      super.init();
      continueUnderBlocks();
      AnomalyShaders.load();
      DataSystem.init();
      IconRender.init();
      ModTab.register();
      RubyOre.init();
      GlumiteOre.init();
      TutorialMap.init();
      fix("anomalies-alloy");
      fix("anomalies-golden-ratio");
      fix("anomalies-arux");

      try {
         CrocusUnit.addPlan(crocus);
      } catch (Throwable var9) {
         Log.err(var9);
      }

      // the ground factory builds the Excavator and the Laser crusher
      try {
         addGroundPlan(excavator, 1200.0F, ItemStack.with(new Object[]{Items.titanium, 20, Items.silicon, 40, Items.copper, 20, Items.lead, 10}));
         addGroundPlan(laserCrusher, 1500.0F, ItemStack.with(new Object[]{AnomalyMod.ruby, 20, Items.silicon, 20, Items.lead, 80, Items.copper, 30}));
         if (groundConstructor != null) groundConstructor.copyPlans();
         if (airConstructor != null) airConstructor.copyPlans();
         if (unitUpgrader != null) unitUpgrader.addUpgrades();
         if (unitUpgraderT3 != null) unitUpgraderT3.addUpgrades();
      } catch (Throwable e) {
         Log.err(e);
      }
   }

   /** adds a unit to the ground factory (after the content is initialised, so the item filter and capacity are raised by hand) */
   static void addGroundPlan(mindustry.type.UnitType unit, float time, ItemStack[] cost) {
      if (unit == null || !(mindustry.content.Blocks.groundFactory instanceof mindustry.world.blocks.units.UnitFactory)) return;
      addPlan((mindustry.world.blocks.units.UnitFactory)mindustry.content.Blocks.groundFactory, unit, time, cost);
   }

   /** the same for any unit factory */
   static void addPlan(mindustry.world.blocks.units.UnitFactory f, mindustry.type.UnitType unit, float time, ItemStack[] cost) {
      f.plans.add(new mindustry.world.blocks.units.UnitFactory.UnitPlan(unit, time, cost));
      for (ItemStack s : cost) {
         int id = s.item.id;
         if (f.itemFilter != null && id < f.itemFilter.length) f.itemFilter[id] = true;
         if (f.capacities != null && id < f.capacities.length) f.capacities[id] = Math.max(f.capacities[id], s.amount * 2);
         f.itemCapacity = Math.max(f.itemCapacity, s.amount * 2);
      }
   }

   /**
    * Conveyors, conduits and ducts go on for half a tile under every block of the mod they are joined to, so there is no bare
    * ground in the cut corners. The game does it itself for blocks that are not a full square (squareSprite = false); under
    * a full square the extra piece is simply hidden. The conveyors and pipes themselves stay as they are: they lie on the same level.
    */
   static void continueUnderBlocks() {
      for (mindustry.world.Block b : Vars.content.blocks()) {
         if (b.name.startsWith("anomalies-") && !(b instanceof mindustry.world.blocks.Autotiler)) b.squareSprite = false;
      }
   }

   static void fix(String var0) {
      try {
         MappableContent var1 = Vars.content.getByName(ContentType.unit, var0);
         if (!(var1 instanceof UnitType)) {
            return;
         }

         UnitType.class.getField("legPhysicsLayer").setBoolean(var1, false);
      } catch (Throwable var2) {
         Log.err(var2);
      }

   }
}

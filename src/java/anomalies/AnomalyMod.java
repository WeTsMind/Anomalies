package anomalies;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureAtlas;
import arc.math.Angles;
import arc.math.Mathf;
import mindustry.content.Liquids;
import mindustry.entities.Effect;
import mindustry.world.draw.DrawDefault;
import mindustry.world.draw.DrawFlame;
import mindustry.world.draw.DrawLiquidTile;
import mindustry.world.draw.DrawMulti;
import mindustry.world.draw.DrawRegion;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.ctype.ContentType;
import mindustry.ctype.MappableContent;
import mindustry.mod.Mod;
import mindustry.type.Category;
import mindustry.type.LiquidStack;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OreBlock;
import mindustry.world.blocks.units.UnitFactory;
import mindustry.world.consumers.ConsumeItems;
import arc.struct.Seq;

public class AnomalyMod extends Mod {
   public static Block tzinch;
   public static Block projector;
   public static Block command;
   public static Block wallBreaker;
   public static UnitType hunter;
   public static Item gold;
   public static Block goldOre;
   public static Item ruby;
   public static Block rubyOre;
   public static Item aquatium;
   public static Block aquatiumOre;
   public static Item glumite;
   public static Block glumiteOre;
   public static Block cliffCrusher;
   public static Item chondrite;
   public static Block chondriteOre;
   public static Block thermalSeparator;
   public static Item quartz;
   public static Block quartzOre;
   public static Block quartzGrinder;
   public static Block siliconFurnace;
   public static Liquid liquidGold;
   public static Item goldNugget;
   public static Item stone;
   public static Block goldCrucible;
   public static Block cryoMold;
   public static Block impactQuarry;
   public static Block jackhammerDrill;
   public static Block autoImpactDrill;
   public static Block laserQuarry;
   public static Block blastQuarry;
   public static Block stash;
   public static Block cache;
   public static Block geothermalPlant;
   public static Block quartzBridge;
   public static Block cryoMixer;
   public static Block waterHeater;
   public static Item quartzGlass;
   public static Block quartzFurnace;
   public static Block impactGenerator;
   public static Liquid syntheticFuel;
   public static Liquid carbonDioxide;
   public static Block distillationMachine;
   public static Block bigDistillationMachine;
   public static Block hugeFuelGenerator;
   public static Item potato;
   public static Block potatoFarm;
   public static Block bioreactor;
   public static Block exhaustPipe;
   public static Block anomalyShield;
   public static Block windGust;
   public static Block windTurbine;
   public static Block modernBattery;
   public static Block modularTungstenWall;
   public static Block leadWall;
   public static Block smallLeadWall;
   public static Block glumiteWall;
   public static Block smallGlumiteWall;
   public static Block aquatiumWall;
   public static Block smallAquatiumWall;
   public static Block efernumWall;
   public static Block smallEfernumWall;
   public static Block trashBurner;
   public static Block meteorWall;
   public static Block meteorFloor;
   public static Item antiTankExplosive;
   public static Item efernumAlloy;
   public static ModuleBlock explosionModule;
   public static ModuleBlock smallExplosionModule;
   public static ModuleBlock shieldModule;
   public static ModuleBlock smallShieldModule;
   public static Block fuelGenerator;
   public static Block solarPanel;
   public static Block largeSolarPanel;
   public static Block quartzDuct;
   public static Block modernOverflowGate;
   public static Block modernUnderflowGate;
   public static Block modernJunction;
   public static Block modernRouter;
   public static Block modernLiquidRouter;
   public static Block quartzConduit;
   public static Block quartzLiquidBridge;
   public static Block modernLiquidTank;
   public static Block modernUnloader;
   public static Block modernCistern;
   public static Block omniNode;
   public static Block beamMirror;
   public static Block roboClaw;
   public static Block extendedClaw;
   public static Block explosiveMixer;
   public static Block slagMixer;
   public static Block smallPayloadConveyor;
   public static Block berylliumCrucible;
   public static Block efernumCrucible;
   public static Block minigunTurret;
   public static Block armageddon;

   /** White steam puffs rising from the cryogenic mold while it works. */
   static final Effect moldSteam = new Effect(70.0F, e -> {
      Draw.color(Color.valueOf("e8f1f5"), 0.55F * e.fout());
      Angles.randLenVectors(e.id, 3, 2.0F + e.finpow() * 9.0F, (x, y) -> Fill.circle(e.x + x, e.y + y + e.fin() * 6.0F, 0.8F + e.fin() * 2.2F));
      Draw.reset();
   });

   /** Blackish smoke rising from the gold crucible while it works. */
   static final Effect crucibleSmoke = new Effect(110.0F, e -> {
      Draw.color(Color.valueOf("2b2b2e"), Color.valueOf("575759"), e.fin());
      Draw.alpha(0.7F * e.fout());
      Angles.randLenVectors(e.id, 3, 1.0F + e.finpow() * 6.0F, (x, y) -> Fill.circle(e.x + x + e.fin() * 2.0F, e.y + y + e.fin() * 14.0F, 1.0F + e.fin() * 3.2F));
      Draw.reset();
   });

   /** Grey smoke out of one hole of the efernum crucible: starts as wide as the hole, rises and spreads. */
   static final Effect holeSmoke = new Effect(100.0F, e -> {
      Draw.color(Color.valueOf("4a4a4d"), Color.valueOf("8a8a8c"), e.fin());
      Draw.alpha(0.5F * e.fout() * Mathf.clamp(e.fin() * 8.0F));
      Angles.randLenVectors(e.id, 2, 0.5F + e.finpow() * 3.5F, (x, y) -> Fill.circle(e.x + x + e.fin() * 2.0F, e.y + y + e.fin() * 12.0F, 0.9F + e.fin() * 2.4F));
      Draw.reset();
   });

   /** the holes of the efernum crucible: x, y from the centre of the block, world units */
   static final float[] EFERNUM_HOLES = {0.0F, 0.0F, 0.0F, 11.9F, 0.0F, -11.9F, -11.9F, 0.0F, 11.9F, 0.0F,
      -8.7F, 8.8F, 8.8F, 8.8F, -8.7F, -8.7F, 8.8F, -8.7F};

   public void loadContent() {
      tzinch = new TzinchBlock("tzinch-block");
      command = new CommandBlock2("command-block");
      hunter = new AnomalyHunter("hunter");
      // gold: hardness of titanium (3), so a pneumatic drill or better mines it
      gold = new Item("gold", Color.valueOf("f5b73c")) {
         {
            this.hardness = 3;
         }
      };
      goldOre = new OreBlock("gold-ore", gold);
      ((Floor)goldOre).variants = 3;
      ((OreBlock)goldOre).oreDefault = true;
      ((OreBlock)goldOre).oreThreshold = 0.86F;
      ((OreBlock)goldOre).oreScale = 24.0F;
      // ruby: hardness of titanium (3), so a pneumatic drill or better mines it; ore sprites ruby-ore1/2, item sprite ruby.png
      ruby = new Item("ruby", Color.valueOf("e0102a")) {
         {
            this.hardness = 3;
         }
      };
      rubyOre = new OreBlock("ruby-ore", ruby);
      ((Floor)rubyOre).variants = 2;
      // not in the editor's noise generation: ruby deposits are hexagons, laid by RubyOre when a new map starts
      // glumite: a wall ore (like vanilla beryllium in walls); veins laid on natural walls by GlumiteOre when a new map starts;
      // ore sprites glumite-wall-ore1/2, item sprite glumite.png
      glumite = new Item("glumite", Color.valueOf("82a467")) {
         {
            this.hardness = 3;
         }
      };
      glumiteOre = new OreBlock("glumite-wall-ore", glumite);
      ((Floor)glumiteOre).variants = 2;
      ((OreBlock)glumiteOre).wallOre = true;
      // meteor wall: a rock wall for the map editor, like the vanilla stone wall; sprites meteor-wall1, meteor-wall2 in sprites/blocks/environment (the game takes the ground and walls only from there)
      meteorWall = new mindustry.world.blocks.environment.StaticWall("meteor-wall");
      meteorWall.variants = 2;
      meteorWall.mapColor.set(Color.valueOf("3c4448"));
      // meteor floor: the ground that goes with it, for the map editor; sprites meteor-floor1..3 (picked at random per tile) in the same folder
      meteorFloor = new Floor("meteor-floor", 3);
      ((Floor)meteorFloor).wall = meteorWall;
      meteorFloor.mapColor.set(Color.valueOf("2c3138"));
      // carbonaceous chondrite: a second coal, same stats as vanilla coal (hardness 2, burns like coal); ore sprites carbonaceous-chondrite-ore1..4
      chondrite = new Item("carbonaceous-chondrite", Color.valueOf("2e1919")) {
         {
            this.hardness = Items.coal.hardness;
            this.flammability = Items.coal.flammability;
            this.explosiveness = Items.coal.explosiveness;
            this.radioactivity = Items.coal.radioactivity;
            this.charge = Items.coal.charge;
            this.cost = Items.coal.cost;
            this.buildable = false;
         }
      };
      chondriteOre = new OreBlock("carbonaceous-chondrite-ore", chondrite);
      ((Floor)chondriteOre).variants = 4;
      ((OreBlock)chondriteOre).oreDefault = true;
      ((OreBlock)chondriteOre).oreThreshold = 0.85F;
      ((OreBlock)chondriteOre).oreScale = 25.0F;
      // quartz: a plain ore item for now (no recipes yet), hardness 2 like coal; ore sprites quartz-ore1..3, item sprite quartz.png
      quartz = new Item("quartz", Color.valueOf("d1cdca")) {
         {
            this.hardness = 2;
            this.cost = 0.7F;
         }
      };
      quartzOre = new OreBlock("quartz-ore", quartz);
      ((Floor)quartzOre).variants = 3;
      ((OreBlock)quartzOre).oreDefault = true;
      ((OreBlock)quartzOre).oreThreshold = 0.86F;
      ((OreBlock)quartzOre).oreScale = 24.0F;
      // aquatium: as hard as tungsten, so only the strongest drills mine it; ore sprites aquatium-ore1..3, item sprite aquatium.png
      aquatium = new Item("aquatium", Color.valueOf("5880a1")) {
         {
            this.hardness = Items.tungsten.hardness;
            this.cost = 1.0F;
         }
      };
      aquatiumOre = new OreBlock("aquatium-ore", aquatium);
      ((Floor)aquatiumOre).variants = 3;
      ((OreBlock)aquatiumOre).oreDefault = true;
      ((OreBlock)aquatiumOre).oreThreshold = 0.88F;
      ((OreBlock)aquatiumOre).oreScale = 25.0F;
      // only the laser quarry mines aquatium: every vanilla drill (and other mods' drills loaded before this one) is told not to
      for (Block b : Vars.content.blocks()) {
         if (b instanceof mindustry.world.blocks.production.Drill) {
            mindustry.world.blocks.production.Drill d = (mindustry.world.blocks.production.Drill) b;
            if (d.blockedItems == null) d.blockedItems = d.blockedItem == null ? new arc.struct.Seq<>() : arc.struct.Seq.with(d.blockedItem);
            d.blockedItems.add(aquatium);
         } else if (b instanceof mindustry.world.blocks.production.BeamDrill) {
            mindustry.world.blocks.production.BeamDrill d = (mindustry.world.blocks.production.BeamDrill) b;
            if (d.blockedItems == null) d.blockedItems = d.blockedItem == null ? new arc.struct.Seq<>() : arc.struct.Seq.with(d.blockedItem);
            d.blockedItems.add(aquatium);
         }
      }
      // quartz grinder: 5 quartz -> 3 sand every 5 seconds, no power; drawn bottom (Layer 2), the fan (Layer 3) spinning
      // counter-clockwise only while it works, then the frame (Layer 1) on top
      quartzGrinder = new GenericCrafter("quartz-grinder") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 10, Items.lead, 20}));
            this.size = 1;
            this.health = 80;
            this.craftTime = 300.0F;
            this.itemCapacity = 10;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.quartz, 5}));
            this.outputItem = new ItemStack(Items.sand, 3);
            this.craftEffect = mindustry.content.Fx.pulverize;
            this.updateEffect = mindustry.content.Fx.pulverizeSmall;
            this.updateEffectChance = 0.03F;
            this.ambientSound = mindustry.gen.Sounds.loopGrind;
            this.ambientSoundVolume = 0.025F;
            // positive rotation = counter-clockwise in Mindustry
            this.drawer = new DrawMulti(new DrawRegion("-bottom"), new DrawRegion("-rotator", 2.0F, true), new DrawDefault());
         }
      };
      // silicon furnace: 3 chondrite + 2 sand -> 1 silicon every second, 40 power units/second; a flame like the silicon smelter's
      // burns under the glass while it works (-top is an empty sprite, so DrawFlame draws only the flame and its light)
      siliconFurnace = new GenericCrafter("silicon-furnace") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.graphite, 10, Items.lead, 30, Items.copper, 15}));
            this.size = 2;
            this.health = 200;
            this.craftTime = 60.0F;
            this.itemCapacity = 10;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.chondrite, 3, Items.sand, 2}));
            this.consumePower(40.0F / 60.0F);
            this.outputItem = new ItemStack(Items.silicon, 1);
            this.craftEffect = mindustry.content.Fx.smeltsmoke;
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.07F;
            // smaller flame than the smelter's (max ~2.7 world units), so it stays inside the glass (inner part ~3 units from the centre)
            DrawFlame flame = new DrawFlame(Color.valueOf("ffef99"));
            flame.flameRadius = 2.0F;
            flame.flameRadiusMag = 0.6F;
            flame.flameRadiusIn = 1.2F;
            flame.flameRadiusInMag = 0.4F;
            this.drawer = new DrawMulti(new DrawDefault(), flame, new DrawRegion("-glass"));
         }
      };
      // the silicon smelter and graphite press take chondrite in place of coal
      acceptChondrite(Blocks.siliconSmelter);
      acceptChondrite(Blocks.graphitePress);
      // thermal separator: 2 chondrite -> 1 graphite every second, needs no power;
      // a flame like the silicon smelter's burns over the rhombus while it works (-top = the rhombus, drawn by DrawFlame with the glow)
      thermalSeparator = new GenericCrafter("thermal-separator") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 60, Items.lead, 25}));
            this.size = 2;
            this.health = 200;
            this.craftTime = 60.0F;
            this.itemCapacity = 10;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.chondrite, 2}));
            this.outputItem = new ItemStack(Items.graphite, 1);
            this.craftEffect = mindustry.content.Fx.smeltsmoke;
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.07F;
            this.drawer = new DrawMulti(new DrawDefault(), new DrawRegion("-rhombus"), new DrawFlame(Color.valueOf("ffef99")));
         }
      };
      // liquid gold: for now just a liquid (colour taken from its sprite)
      liquidGold = new Liquid("liquid-gold", Color.valueOf("ffd27f")) {
         {
            this.viscosity = 0.7F;
            this.temperature = 0.8F;
            this.heatCapacity = 0.6F;
         }
      };
      // two plain items for now (no recipes yet)
      goldNugget = new Item("gold-nugget", Color.valueOf("ffd27f"));
      stone = new Item("stone", Color.valueOf("646469"));
      // quartz glass (made in the quartz furnace); created here because the gold crucible's cost uses it
      quartzGlass = new Item("quartz-glass", Color.valueOf("dcdad8")) {
         {
            this.cost = 1.0F;
         }
      };
      // gold crucible (3x3): 5 gold -> 3 liquid gold + 10 stone per second, 150 power units/second; the top layer turns
      // with the rotation and shows the outputs (liquid gold in front, stone on the sides, gold taken in from the back)
      goldCrucible = new GoldCrucible("gold-crucible");

      // cryogenic mold (3x1): 12 liquid gold + 18 cryofluid/second + 60 power units/second -> 3 gold nuggets every 5 seconds;
      // liquid gold shows between the bottom and the body, the yellow lines glow and steam rises while it works
      cryoMold = new CryoMold("cryogenic-mold");

      // impact quarry: after the ores and gold nuggets, it mines them and costs nuggets
      // runs on power instead of fuel: 50 power units per 10 s strike, drawn steadily (5/s); without power the charge and the hammer stop
      impactQuarry = new ImpactQuarry("impact-quarry") {{
         this.needsFuel = false;
         // the rhombus cut out of the middle (impact-quarry-hammer) rises before each strike, over the arms
         this.hammerOnTop = true;
         this.consumePower(50.0F / ImpactQuarry.STRIKE_TIME);
      }};
      // jackhammer drill (drill1.ase): a plain spinning 2x2 drill (vanilla Drill: base, -rotator spinning, -top), cheap and slow
      jackhammerDrill = new SpinDrill("jackhammer-drill", 600.0F, Items.lead, Items.copper, AnomalyMod.gold, Items.sand, Items.coal,
            AnomalyMod.chondrite, AnomalyMod.quartz, Items.scrap);
      jackhammerDrill.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 20}));
      jackhammerDrill.health = 160;
      // automatic drill (drill2.ase; the internal name stays for old saves): a spinning 2x2 drill, faster, also takes titanium and ruby
      autoImpactDrill = new SpinDrill("auto-impact-drill", 400.0F, Items.lead, Items.copper, AnomalyMod.gold, Items.sand, Items.coal,
            AnomalyMod.chondrite, AnomalyMod.quartz, Items.scrap, Items.titanium, AnomalyMod.ruby);
      autoImpactDrill.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{Items.copper, 30, Items.graphite, 15}));
      autoImpactDrill.health = 220;
      // created after ruby and quartz exist: its cost uses them
      wallBreaker = new WallBreaker("wall-breaker");
      // stash: a 2x2 storage for 400 items (each kind), like the vanilla container; the CELL layer (stash-team) is
      // tinted with the team colour, its shading kept
      stash = new mindustry.world.blocks.storage.StorageBlock("stash") {
         {
            this.requirements(Category.effect, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 50, AnomalyMod.gold, 40}));
            this.size = 2;
            this.health = 400;
            this.itemCapacity = 400;
            this.scaledHealth = 55.0F;
            this.buildType = () -> new StorageBuild() {
               @Override
               public void draw() {
                  Draw.rect(this.block.region, this.x, this.y);
                  if (this.block.teamRegion != null && this.block.teamRegion.found()) {
                     Draw.color(this.team.color);
                     Draw.rect(this.block.teamRegion, this.x, this.y);
                     Draw.color();
                  }
               }
            };
         }
      };
      // cache (shown as "Склеп" / Crypt, sklep.ase; the internal name stays for old saves): a 3x3 storage for 1500 items (each kind), like the vanilla vault
      cache = new mindustry.world.blocks.storage.StorageBlock("cache") {
         {
            this.requirements(Category.effect, BuildVisibility.shown, ItemStack.with(new Object[]{Items.titanium, 50, AnomalyMod.goldNugget, 20}));
            this.size = 3;
            this.health = 900;
            this.itemCapacity = 1500;
            this.scaledHealth = 55.0F;
            // the frame layer (cache-team) is tinted with the team colour, its shading kept
            this.buildType = () -> new StorageBuild() {
               @Override
               public void draw() {
                  Draw.rect(this.block.region, this.x, this.y);
                  if (this.block.teamRegion != null && this.block.teamRegion.found()) {
                     Draw.color(this.team.color);
                     Draw.rect(this.block.teamRegion, this.x, this.y);
                     Draw.color();
                  }
               }
            };
         }
      };
      // geothermal power plant: power by the heat of the floor (like the thermal generator), 110/s at 100%;
      // created after quartz exists: its cost uses it
      geothermalPlant = new GeothermalPlant("geothermal-plant");
      // quartz bridge conveyor: links to any quartz bridge within 6 tiles, at any angle; 12 items/s
      quartzBridge = new QuartzBridge("quartz-bridge-conveyor");
      // cryofluid mixer: quartz + ruby + water + power -> cryofluid
      cryoMixer = new CryoMixer("cryo-mixer");
      // water heater: melts ice / snowy ice / snow into water with power
      waterHeater = new WaterHeater("water-heater");
      // quartz furnace: 2 quartz -> 1 quartz glass every 5 seconds, 20 power units/second;
      // the orange stripes (-heat) glow while it works
      quartzFurnace = new GenericCrafter("quartz-furnace") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.graphite, 20, Items.lead, 30}));
            this.size = 2;
            this.health = 200;
            this.craftTime = 300.0F;
            this.itemCapacity = 10;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.quartz, 2}));
            this.consumePower(20.0F / 60.0F);
            this.outputItem = new ItemStack(AnomalyMod.quartzGlass, 1);
            this.craftEffect = mindustry.content.Fx.smeltsmoke;
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.07F;
            mindustry.world.draw.DrawGlowRegion heat = new mindustry.world.draw.DrawGlowRegion("-heat");
            heat.color = Color.valueOf("ff8a3d");
            heat.alpha = 0.9F;
            // a flame in the middle, like the silicon smelter's (-top is an empty sprite, so only the flame and its light are drawn)
            this.drawer = new DrawMulti(new DrawDefault(), heat, new DrawFlame(Color.valueOf("ffef99")));
         }
      };
      // impact generator (2x1): burns 1 chondrite a second for 60 power units/second and gives off 10 carbon dioxide a second, the orange strikers beat back and forth
      // carbon dioxide: a gas, the by-product of the impact generator; icon carbon-dioxide.png
      carbonDioxide = new Liquid("carbon-dioxide", Color.valueOf("7d7071")) {{
         this.gas = true;
         this.flammability = 0.0F;
         this.explosiveness = 0.0F;
         this.temperature = 0.5F;
      }};
      impactGenerator = new ImpactGenerator("impact-generator");
      // potato: grown in the garden bed; icon potato.png (potato.ase)
      potato = new Item("potato", Color.valueOf("b5734d"));
      // anti-tank explosive: blows up harder than blast compound, burns less readily
      antiTankExplosive = new Item("anti-tank-explosive", Color.valueOf("fb605e")) {{
         this.explosiveness = 1.6F;
         this.flammability = 0.3F;
         this.cost = 1.2F;
      }};
      // efernum alloy (efernum.ase): an alloy, not mined; nothing makes it yet
      efernumAlloy = new Item("efernum-alloy", Color.valueOf("9caf88")) {{
         this.cost = 1.2F;
      }};
      // garden bed (2x2): 20 carbon dioxide/s + 80 power/s -> 5 potatoes every 10 seconds, the potatoes grow with the timer
      potatoFarm = new PotatoFarm("potato-farm", potato, carbonDioxide);
      // bioreactor (3x3): 10 potatoes every 3 seconds -> 2000 power/s, green liquid swirls and bubbles in the ring
      bioreactor = new Bioreactor("bioreactor", potato);
      // exhaust pipe (1x1): only throws liquids and gases out, never passes them on; rate 1..10 set by clicking it
      exhaustPipe = new ExhaustPipe("exhaust-pipe");
      // anomalous shield (2x2): a round purple force field, radius 8 blocks, 600 health, 80/s regen, back 30 s after breaking
      anomalyShield = new AnomalyShield("anomaly-shield");
      // wind gust: an invisible wall overlay for the map editor (like a wall ore); blows units away in 4 directions, 4 blocks
      windGust = new WindGust("wind-gust");
      windTurbine = new WindTurbine("wind-turbine");
      // cliff crusher (2x2): faces a rock wall and crushes the glumite in it, 0.7 per second
      cliffCrusher = new CliffCrusher("cliff-crusher");
      // upgraded battery (1x1): 5000 power; the light strip goes from light grey to golden brown with the charge
      modernBattery = new ModernBattery("modern-battery");
      // modular tungsten wall (2x2): 2000 health; a 2x2 module is placed onto it from the build menu
      modularTungstenWall = new ModularWall("modular-tungsten-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{Items.tungsten, 24, Items.silicon, 8}));
         this.size = 2;
         this.health = 2000;
      }};
      // glumite wall (2x2): 1500 health, takes 2x2 modules
      glumiteWall = new ModularWall("glumite-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{glumite, 24}));
         this.size = 2;
         this.health = 1500;
      }};
      // small glumite wall (1x1): 900 health, takes only 1x1 modules
      smallGlumiteWall = new ModularWall("small-glumite-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{glumite, 8}));
         this.size = 1;
         this.health = 900;
      }};
      // aquatium wall (2x2): 2600 health, takes modules like the other modular walls
      aquatiumWall = new ModularWall("aquatium-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{aquatium, 24}));
         this.size = 2;
         this.health = 2600;
      }};
      // small aquatium wall (1x1): 1200 health, takes only 1x1 modules
      smallAquatiumWall = new ModularWall("small-aquatium-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{aquatium, 8}));
         this.size = 1;
         this.health = 1200;
      }};
      // efernum wall (2x2): 4000 health, no modules; may throw the unit that attacks it 2 tiles away for 300 damage
      efernumWall = new EfernumWall("efernum-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{efernumAlloy, 24}));
         this.size = 2;
         this.health = 4000;
      }};
      // small efernum wall (1x1): 1900 health, throws attackers away like the big one
      smallEfernumWall = new EfernumWall("small-efernum-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{efernumAlloy, 8}));
         this.size = 1;
         this.health = 1900;
      }};
      // lead wall (2x2): 1100 health, no modules; like plastanium walls it blocks power node lasers and absorbs lasers
      leadWall = new mindustry.world.blocks.defense.Wall("lead-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 24}));
         this.size = 2;
         this.health = 1100;
         this.insulated = true;
         this.absorbLasers = true;
      }};
      // small lead wall (1x1): 500 health, otherwise the same as the big one
      smallLeadWall = new mindustry.world.blocks.defense.Wall("small-lead-wall") {{
         this.requirements(Category.defense, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 8}));
         this.size = 1;
         this.health = 500;
         this.insulated = true;
         this.absorbLasers = true;
      }};
      // explosion module (2x2, 20 anti-tank explosive), placed onto a modular wall: when the wall is destroyed it deals
      // 550 damage to enemies within 4 tiles
      explosionModule = new ExplosionModule("explosion-module");
      // small explosion module (1x1, 8 anti-tank explosive), for 1x1 modular walls: 100 damage within 3 tiles
      smallExplosionModule = new ExplosionModule("small-explosion-module", 1, 8, 100F, 3F);
      // shield module (2x2): a square force field over the wall, with half of the wall's health
      shieldModule = new ShieldModule("shield-module");
      // small shield module (1x1), for 1x1 modular walls: the field has 30% of the wall's health
      smallShieldModule = new ShieldModule("small-shield-module", 1, 0.3F, ItemStack.with(new Object[]{goldNugget, 10, ruby, 20, Items.silicon, 20}));
      WallModules.init();
      // synthetic fuel: a highly flammable liquid (burns and explodes more readily than oil); icon synthetic-fuel.png
      syntheticFuel = new Liquid("synthetic-fuel", DistillationMachine.FUEL_COLOR) {{
         this.flammability = 1.6F;
         this.explosiveness = 1.4F;
         this.viscosity = 0.5F;
         this.temperature = 0.5F;
         this.heatCapacity = 0.4F;
      }};
      // distillation machine (2x2): 2 chondrite + 10 water/s + 35 power/s -> 10 synthetic fuel/s; the tank fills with water,
      // turns the fuel's colour while it works, and the impeller under the liquid turns
      distillationMachine = new DistillationMachine("distillation-machine", syntheticFuel);
      // big distillation machine (3x3): 10 chondrite + 20 water/s + 5 slag/s + 100 power/s -> 40 synthetic fuel/s
      bigDistillationMachine = new DistillationMachine("big-distillation-machine", syntheticFuel, true);
      // fuel generator (2x2): 7 synthetic fuel/s -> 115 power/s + 25 carbon dioxide/s; blows up when 100 gas fill it
      fuelGenerator = new FuelGenerator("fuel-generator", syntheticFuel, carbonDioxide);
      // huge fuel generator (3x3): 30 synthetic fuel/s -> 1200 power/s + 100 carbon dioxide/s
      hugeFuelGenerator = new FuelGenerator("huge-fuel-generator", syntheticFuel, carbonDioxide, true);
      // solar panel (2x2): 50 power units/second in full light (less at night and with the map's solar multiplier);
      // its corner legs lie under other blocks and unfold when it is built
      solarPanel = new LargeSolarPanel("solar-panel", false) {{
         this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.quartz, 20, AnomalyMod.ruby, 20, Items.copper, 20, Items.lead, 10}));
         this.health = 200;
         this.powerProduction = 50.0F / 60.0F;
         this.legX = new float[]{-27.0F, 27.0F, -27.0F, 27.0F};
         this.legY = new float[]{27.0F, 27.0F, -27.0F, -27.0F};
      }};
      // large portable solar panel (4x2): 160 power units/second in full light
      largeSolarPanel = new LargeSolarPanel("large-solar-panel", true) {{
         this.requirements(Category.power, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.gold, 20, Items.silicon, 50, AnomalyMod.quartzGlass, 25}));
         this.health = 400;
         this.powerProduction = 160.0F / 60.0F;
         this.legX = new float[]{-59.0F, 59.0F, -59.0F, 59.0F};
         this.legY = new float[]{27.0F, 27.0F, -27.0F, -27.0F};
      }};
      // quartz duct: 15 items/second, holds 2 items, joins like a conveyor
      quartzDuct = new QuartzDuct("quartz-duct");
      modernOverflowGate = new ModernOverflowGate("modern-overflow-gate", false);
      modernUnderflowGate = new ModernOverflowGate("modern-underflow-gate", true);
      modernJunction = new ModernJunction("modern-junction");
      modernRouter = new ModernRouter("modern-router");
      // modernised unloader: the vanilla unloader for 5 lead
      modernUnloader = new ModernUnloader("modern-unloader");
      // liquid router with three modes, switched by a right click
      modernLiquidRouter = new ModeLiquidRouter("modern-liquid-router");
      // quartz conduit: a plain conduit for 1 quartz glass
      quartzConduit = new QuartzConduit("quartz-conduit");
      // quartz bridge conduit: the quartz bridge conveyor for liquids (any angle, 6 tiles)
      quartzLiquidBridge = new QuartzLiquidBridge("quartz-bridge-conduit");
      // modernised liquid tank: 2x2, 800 units
      modernLiquidTank = new ModernLiquidTank("modern-liquid-tank");
      // modernised cistern: 3x3, 2000 units
      modernCistern = new ModernLiquidTank("modern-cistern", 3, 2000.0F, 1000, 8.0F, 100, 30);
      // ruby power beam (was the omnidirectional node; the name stays for old saves): beams only along the 4 diagonals
      omniNode = new OmniNode("omni-node");
      // beam mirror: sends a power beam that hits it on at the angle set in its menu
      beamMirror = new BeamMirror("beam-mirror");
      // robo claw: carries blocks, tier-1 units or items between two chosen tiles as far as its arm reaches
      roboClaw = new RoboClaw("robo-claw");
      // extended claw: the same with two elbows, 3x3 blocks, tier-2 units and 45 items
      extendedClaw = new ExtendedClaw("extended-claw");
      // beryllium crucible (beryltiegel.ase): 3 glumite -> 2 beryllium, 40 power/s; the coil (-top, heat layer) glows while it works
      berylliumCrucible = new GenericCrafter("beryllium-crucible") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.graphite, 20, Items.lead, 30, AnomalyMod.ruby, 20}));
            this.size = 2;
            this.health = 200;
            this.craftTime = 60.0F;
            this.itemCapacity = 10;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.glumite, 3}));
            this.consumePower(40.0F / 60.0F);
            this.outputItem = new ItemStack(Items.beryllium, 2);
            this.craftEffect = mindustry.content.Fx.smeltsmoke;
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.07F;
            // the game's heat red, added on top of the background (layer -1: stays in the draw order, under the base)
            mindustry.world.draw.DrawGlowRegion heat = new mindustry.world.draw.DrawGlowRegion("-top");
            heat.color = new Color(1.0F, 0.22F, 0.22F, 0.8F);
            heat.layer = -1.0F;
            // bottom to top as in the .ase: background, heat, base
            this.drawer = new DrawMulti(new DrawRegion("-background"), heat, new DrawDefault());
         }
      };
      // efernum crucible (fernumtigel.ase), 4x4: 5 glumite + 3 silicon + 2 gold nuggets + 50 water/s -> 1 efernum alloy,
      // 190 power/s; the heat layer (-top) glows around the holes while it works
      efernumCrucible = new GenericCrafter("efernum-crucible") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{
               AnomalyMod.goldNugget, 100, Items.tungsten, 120, AnomalyMod.glumite, 200, Items.silicon, 100, Items.graphite, 85}));
            this.size = 4;
            this.health = 640;
            this.craftTime = 60.0F;
            this.itemCapacity = 15;
            this.liquidCapacity = 100.0F;
            this.consumeItems(ItemStack.with(new Object[]{AnomalyMod.glumite, 5, Items.silicon, 3, AnomalyMod.goldNugget, 2}));
            this.consumeLiquid(mindustry.content.Liquids.water, 50.0F / 60.0F);
            this.consumePower(190.0F / 60.0F);
            this.outputItem = new ItemStack(AnomalyMod.efernumAlloy, 1);
            this.craftEffect = mindustry.content.Fx.smeltsmoke;
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.07F;
            // the heat layer is white with soft edges, like the game's own heat sprites: tinted the game's heat red and added on top
            mindustry.world.draw.DrawGlowRegion heat = new mindustry.world.draw.DrawGlowRegion("-top");
            heat.color = new Color(1.0F, 0.22F, 0.22F, 0.8F);
            this.drawer = new DrawMulti(new DrawDefault(), heat);
            // smoke out of every hole while it works
            this.buildType = () -> new GenericCrafterBuild() {
               @Override
               public void updateTile() {
                  super.updateTile();
                  if (this.efficiency <= 0.0F || !this.shouldConsume() || this.warmup < 0.3F) return;
                  for (int i = 0; i < EFERNUM_HOLES.length; i += 2) {
                     if (Mathf.chanceDelta(0.025F * this.warmup)) {
                        holeSmoke.at(this.x + EFERNUM_HOLES[i], this.y + EFERNUM_HOLES[i + 1]);
                     }
                  }
               }
            };
         }
      };
      // anti-tank explosive mixer (blastcreator.ase): 2 lead + 3 sand + 2 carbonaceous chondrite + 20 water/s -> 1 anti-tank
      // explosive, 70 power/s; while it works a red liquid boils in the window between the two layers
      explosiveMixer = new GenericCrafter("explosive-mixer") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.lead, 40, Items.silicon, 30, Items.graphite, 40, Items.copper, 20}));
            this.size = 3;
            this.health = 360;
            this.craftTime = 60.0F;
            this.itemCapacity = 10;
            this.liquidCapacity = 40.0F;
            this.consumeItems(ItemStack.with(new Object[]{Items.lead, 2, Items.sand, 3, AnomalyMod.chondrite, 2}));
            this.consumeLiquid(mindustry.content.Liquids.water, 20.0F / 60.0F);
            this.consumePower(70.0F / 60.0F);
            this.outputItem = new ItemStack(AnomalyMod.antiTankExplosive, 1);
            this.drawer = new DrawMulti(new DrawRegion("-bottom"), new DrawBoiling(), new DrawDefault());
         }
      };
      // slag mixer (shlakomes.ase): 2 copper + 2 carbonaceous chondrite -> 20 slag/s, 20 power/s; its slag shows in the round window
      slagMixer = new GenericCrafter("slag-mixer") {
         {
            this.requirements(Category.crafting, BuildVisibility.shown, ItemStack.with(new Object[]{Items.graphite, 20, Items.lead, 40, Items.copper, 10}));
            this.size = 2;
            this.health = 200;
            this.craftTime = 60.0F;
            this.itemCapacity = 10;
            this.liquidCapacity = 60.0F;
            this.consumeItems(ItemStack.with(new Object[]{Items.copper, 2, AnomalyMod.chondrite, 2}));
            this.consumePower(20.0F / 60.0F);
            this.outputLiquid = new mindustry.type.LiquidStack(mindustry.content.Liquids.slag, 20.0F / 60.0F);
            this.ambientSound = mindustry.gen.Sounds.loopSmelter;
            this.ambientSoundVolume = 0.05F;
            // the window is 8 units wide in the middle of the 16-unit block: the slag goes a little under its edge
            this.drawer = new DrawMulti(new DrawRegion("-bottom"), new mindustry.world.draw.DrawBlock() {
               @Override
               public void draw(mindustry.gen.Building build) {
                  // full while it works, even when a conduit takes all the slag away at once; otherwise as much as is left inside
                  float fill = Math.max(build.warmup(), build.liquids.get(mindustry.content.Liquids.slag) / build.block.liquidCapacity);
                  if (fill > 0.001F) mindustry.world.blocks.liquid.LiquidBlock.drawTiledFrames(build.block.size, build.x, build.y, 3.0F, mindustry.content.Liquids.slag, Math.min(fill, 1.0F));
               }
            }, new DrawDefault());
         }
      };
      // trash burner (1x1): burns any item brought to it, 10 power/s
      trashBurner = new TrashBurner("trash-burner");
      // small payload conveyor: a 2x2 vanilla-like payload conveyor with a glow while it moves
      smallPayloadConveyor = new SmallPayloadConveyor("small-payload-conveyor");
      // minigun: 3x3 turret that can stand on top of other blocks (TurretMounts)
      minigunTurret = new MinigunTurret("minigun-turret");
      // armageddon: 3x3 power turret firing the alpha ball lightning
      armageddon = new ArmageddonTurret("armageddon");
      TurretMounts.init((MinigunTurret)minigunTurret);
      // created after aquatium exists: it is fed with aquatium
      projector =new RiftProjector("rift-projector");
      // laser quarry: every ore of the impact quarry (the best of the earlier drills) at +0.22/s, plus the hardest ores;
      // mines continuously on 60 power units/second
      laserQuarry = new LaserQuarry("laser-quarry") {{
         this.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{
            AnomalyMod.quartz, 20, AnomalyMod.ruby, 20, Items.lead, 50, Items.copper, 35, Items.graphite, 30, Items.silicon, 20}));
         this.rates.clear();
         for (arc.struct.ObjectFloatMap.Entry<Item> e : ((ImpactQuarry)AnomalyMod.impactQuarry).rates.entries()) {
            this.rates.put(e.key, Math.round((e.value + 0.22F) * 100.0F) / 100.0F);
         }
         // the hardest ores, only the laser quarry takes them: thorium (hardness 4), tungsten and aquatium (5)
         this.rates.put(Items.thorium, 0.80F);
         this.rates.put(Items.tungsten, 0.72F);
         this.rates.put(AnomalyMod.aquatium, 0.72F);
         this.consumePower(1.0F);
      }};
      // blast quarry (explosion_drill.ase, 4x4): every ore of the laser quarry at +2.00/s, a blast every 10 seconds;
      // 100 power units/second and an anti-tank explosive every 4 seconds
      blastQuarry = new BlastQuarry("blast-quarry", antiTankExplosive) {{
         this.requirements(Category.production, BuildVisibility.shown, ItemStack.with(new Object[]{
            Items.tungsten, 60, AnomalyMod.goldNugget, 30, Items.silicon, 30, AnomalyMod.ruby, 80, Items.graphite, 60}));
         this.rates.clear();
         for (arc.struct.ObjectFloatMap.Entry<Item> e : ((ImpactQuarry)AnomalyMod.laserQuarry).rates.entries()) {
            this.rates.put(e.key, e.value + 2.0F);
         }
         this.consumePower(100.0F / 60.0F);
      }};
   }

   public void init() {
      AnomalyManager.init();
      // meteor map generator: one more filter in the editor's Generate window
      {
         arc.func.Prov<mindustry.maps.filters.GenerateFilter>[] old = mindustry.maps.Maps.allFilterTypes;
         arc.func.Prov<mindustry.maps.filters.GenerateFilter>[] all = java.util.Arrays.copyOf(old, old.length + 1);
         all[old.length] = MeteorFilter::new;
         mindustry.maps.Maps.allFilterTypes = all;
      }
      UiGuard.init();
      RiftSpawner.init();
      OldItems.init();
      WindGust.initEvents();
      RulesHook.init();
      if (Blocks.airFactory instanceof UnitFactory) {
         ((UnitFactory)Blocks.airFactory).plans.add(new UnitFactory.UnitPlan(hunter, 1200.0F, ItemStack.with(new Object[]{Items.silicon, 40, Items.lead, 20})));
      }

      addGoldenRatio();
   }

   /** Replaces the coal in a vanilla block's item input with "coal or carbonaceous chondrite" (same amount); the other items stay as they were. */
   static void acceptChondrite(Block block) {
      final ConsumeItems[] old = new ConsumeItems[1];
      block.removeConsumers(c -> {
         if (c instanceof ConsumeItems && old[0] == null) {
            old[0] = (ConsumeItems)c;
            return true;
         }
         return false;
      });
      if (old[0] == null) return;
      Seq<ItemStack> rest = new Seq<>();
      int coal = 0;
      for (ItemStack s : old[0].items) {
         if (s.item == Items.coal) coal = s.amount;
         else rest.add(s);
      }
      if (rest.any()) block.consumeItems(rest.toArray(ItemStack.class));
      if (coal > 0) block.consume(new ConsumeItemEither(coal, Items.coal, chondrite));
   }

   static void addGoldenRatio() {
      try {
         MappableContent var0 = Vars.content.getByName(ContentType.unit, "anomalies-golden-ratio");
         if (var0 instanceof UnitType && Blocks.groundFactory instanceof UnitFactory) {
            ((UnitFactory)Blocks.groundFactory).plans.add(new UnitFactory.UnitPlan((UnitType)var0, 1200.0F, ItemStack.with(new Object[]{Items.silicon, 20, Items.lead, 15})));
         }

      } catch (Throwable var1) {
      }
   }

}

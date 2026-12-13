package anomalies;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
import arc.struct.Seq;
import arc.scene.ui.layout.Table;
import mindustry.world.modules.ItemModule;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.type.Liquid;
import mindustry.type.LiquidStack;
import mindustry.world.Block;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.production.GenericCrafter;
import mindustry.world.meta.BuildVisibility;

/**
 * A hidden 1x1 tile of a non-square block (Mindustry blocks are square, so like New Horizon does it, the block itself is
 * square and the rest of its shape is made of these parts). A part is placed and removed with its host, passes damage,
 * items and liquids to it, shares its stock and outputs the host's products (a GenericCrafter's output liquids and
 * items) to its own neighbours.
 */
public class MultiPart extends Block {
   public MultiPart(String name) {
      super(name);
      this.size = 1;
      this.health = 100;
      this.solid = true;
      this.update = true;
      this.destructible = true;
      this.breakable = false;
      this.rebuildable = false;
      this.hasItems = true;
      this.hasLiquids = true;
      this.liquidCapacity = 40.0F;
      this.itemCapacity = 10;
      this.buildVisibility = BuildVisibility.hidden;
      this.inEditor = false;
      this.squareSprite = false;
      this.buildType = () -> new PartBuild();
   }

   /** the block these parts belong to: a part conducts power only when its block has power */
   public Block owner;

   public MultiPart owner(Block b) {
      this.owner = b;
      return this;
   }

   @Override
   public void init() {
      // the part block is made in the owner's constructor, so it is initialised after the owner: the owner's power
      // flags are final here. With power the part joins the owner's power graph, conducts it to its neighbours and can
      // be linked by power nodes and hit by beam nodes. (Not consumesPower/outputsPower: the graph would count the part
      // itself as a consumer or producer.)
      if (this.owner != null) {
         this.hasPower = this.owner.hasPower;
         this.connectedPower = this.owner.connectedPower;
         this.conductivePower = this.owner.conductivePower;
         // a part of a block that gives out liquid gives it out too: conduits next to the part bend into it
         this.outputsLiquid = this.owner.outputsLiquid;
      }
      super.init();
      // Block.init marks a powered block without its own power output as a consumer. A part must be neither: the graph
      // would count it as a consumer, and two "consumer" parts side by side would not conduct to each other (vanilla
      // rule), so a part not touching its host would be reached only one way and keep an old graph alive
      this.consumesPower = false;
      this.outputsPower = false;
   }

   /** a block that only takes power: two of them side by side do not share it (vanilla rule) */
   static boolean pureConsumer(Block b) {
      return b.consumesPower && !b.outputsPower && !b.conductivePower;
   }

   /** the tiles at `offsets` from `tile` must be free for the parts */
   public boolean canPlaceParts(Tile tile, Team team, int[][] offsets) {
      for (int[] o : offsets) {
         if (!Build.validPlace(this, team, tile.x + o[0], tile.y + o[1], 0, false)) return false;
      }
      return true;
   }

   /** places the missing parts of `host` (after it is built, after loading, after the editor) */
   public void ensureParts(Building host, int[][] offsets) {
      for (int[] o : offsets) {
         Tile t = Vars.world.tile(host.tile.x + o[0], host.tile.y + o[1]);
         if (t == null) continue;
         if (t.build instanceof PartBuild) {
            PartBuild p = (PartBuild)t.build;
            if (p.link == host.pos() || p.host() == null) p.attach(host);
            continue;
         }
         if (t.build == null && (t.block() == Blocks.air || t.block().alwaysReplace) && !t.solid()) {
            t.setBlock(this, host.team, 0);
            if (t.build instanceof PartBuild) ((PartBuild)t.build).attach(host);
         }
      }
   }

   /** removes the parts of `host` (when it is removed) */
   public static void removeParts(Building host, int[][] offsets) {
      for (int[] o : offsets) {
         Tile t = Vars.world.tile(host.tile.x + o[0], host.tile.y + o[1]);
         if (t != null && t.build instanceof PartBuild && ((PartBuild)t.build).link == host.pos()) t.setAir();
      }
   }

   public class PartBuild extends Building {
      /** position of the host block */
      public int link = -1;
      Building host;
      float orphan;

      void attach(Building h) {
         this.link = h.pos();
         this.host = h;
         // one shared stock: what comes in through a part is the host's, and its products flow out of the parts
         if (h.items != null) this.items = h.items;
         if (h.liquids != null) this.liquids = h.liquids;
         // the power graph is joined in updateTile, never here: attach can run in the middle of a graph change
         // (a block being placed or removed next to the part), and changing the graph there crashes the game
      }

      /** the host only if it is still the real block (not the construct site that replaces it while it is broken) */
      Building liveHost() {
         Building h = this.host;
         return h != null && h.isValid() && h.tile.build == h && (MultiPart.this.owner == null || h.block == MultiPart.this.owner) ? h : null;
      }

      // power: the part is a piece of its host, so it is in the host's graph and passes power on like the host would

      @Override
      public Seq<Building> getPowerConnections(Seq<Building> out) {
         // called while power graphs are rebuilt: only the cached host, no lookup (that could attach)
         Building h = this.liveHost();
         if (this.power == null || h == null || h.power == null) {
            out.clear();
            return out;
         }
         super.getPowerConnections(out);
         if (!out.contains(h, true) && h.team == this.team) out.add(h);
         // the other parts of the same block next to this one, always (both ways), so a graph rebuild from the host
         // reaches every part, also those that do not touch the host
         for (int i = 0; i < this.proximity.size; i++) {
            Building o = this.proximity.get(i);
            if (o instanceof PartBuild && ((PartBuild)o).link == this.link && o.power != null && !out.contains(o, true)) out.add(o);
         }
         return out;
      }

      @Override
      public boolean conductsTo(Building other) {
         Building h = this.liveHost();
         if (h == null || h.power == null) return false;
         if (other == h || other instanceof PartBuild && ((PartBuild)other).link == this.link) return true;
         // like the host: a pure consumer does not share power with a pure consumer next to it
         if (pureConsumer(h.block) && pureConsumer(other.block)) return false;
         return super.conductsTo(other);
      }

      Building host() {
         if (this.host == null || !this.host.isValid() || this.host.tile.build != this.host) {
            this.host = null;
            Building b = this.link == -1 ? null : Vars.world.build(this.link);
            // only the block the part belongs to: while the host is being broken its tile holds a construct site
            if (b != null && b.team == this.team && !(b instanceof PartBuild)
                  && (MultiPart.this.owner == null || b.block == MultiPart.this.owner)) this.attach(b);
         }
         return this.host;
      }

      @Override
      public void updateTile() {
         Building h = this.host();
         if (h == null) {
            // the host is gone: the part goes too
            this.orphan += Time.delta;
            if (this.orphan > 60.0F) {
               Tile t = this.tile;
               Core.app.post(() -> { if (t.build == this) t.setAir(); });
            }
            return;
         }
         this.orphan = 0.0F;
         // after loading a save the graphs are built before the part finds its host: rejoin
         if (this.power != null && h.power != null && this.power.graph != h.power.graph) this.updatePowerGraph();
         if (h.block instanceof GenericCrafter) {
            GenericCrafter gc = (GenericCrafter)h.block;
            if (gc.outputLiquids != null) for (LiquidStack s : gc.outputLiquids) this.dumpLiquid(s.liquid, 2.0F);
            if (gc.outputItems != null) for (ItemStack s : gc.outputItems) this.dump(s.item);
         }
         // a generator's by-product liquid (the impact generator's carbon dioxide)
         if (h.block instanceof mindustry.world.blocks.power.ConsumeGenerator) {
            LiquidStack out = ((mindustry.world.blocks.power.ConsumeGenerator)h.block).outputLiquid;
            if (out != null) this.dumpLiquid(out.liquid, 2.0F);
         }
      }

      @Override
      public void draw() {
         // the host draws the whole sprite
      }

      // hovering or selecting a part shows the host: its name, icon, health, bars, stock and flow rates
      // (the part's own item and liquid modules are only placeholders and must never be shown)

      @Override
      public void display(Table table) {
         Building h = this.host();
         if (h != null) h.display(table);
         else super.display(table);
      }

      @Override
      public void displayBars(Table table) {
         Building h = this.host();
         if (h != null) h.displayBars(table);
         else super.displayBars(table);
      }

      @Override
      public void displayConsumption(Table table) {
         Building h = this.host();
         if (h != null) h.displayConsumption(table);
         else super.displayConsumption(table);
      }

      @Override
      public String getDisplayName() {
         Building h = this.host();
         return h != null ? h.getDisplayName() : super.getDisplayName();
      }

      @Override
      public TextureRegion getDisplayIcon() {
         Building h = this.host();
         return h != null ? h.getDisplayIcon() : super.getDisplayIcon();
      }

      @Override
      public float getDisplayEfficiency() {
         Building h = this.host();
         return h != null ? h.getDisplayEfficiency() : super.getDisplayEfficiency();
      }

      @Override
      public ItemModule flowItems() {
         Building h = this.host();
         return h != null ? h.flowItems() : super.flowItems();
      }

      @Override
      public void drawSelect() {
         Building h = this.host();
         if (h != null) h.drawSelect();
      }

      @Override
      public void damage(float amount) {
         Building h = this.host();
         if (h != null) h.damage(amount);
         else super.damage(amount);
      }

      @Override
      public boolean canPickup() {
         return false;
      }

      @Override
      public boolean acceptItem(Building source, Item item) {
         Building h = this.host();
         return h != null && source != h && !(source instanceof PartBuild) && h.acceptItem(source, item);
      }

      @Override
      public void handleItem(Building source, Item item) {
         Building h = this.host();
         if (h != null) h.handleItem(source, item);
      }

      @Override
      public boolean acceptLiquid(Building source, Liquid liquid) {
         Building h = this.host();
         return h != null && source != h && !(source instanceof PartBuild) && h.acceptLiquid(source, liquid);
      }

      @Override
      public void handleLiquid(Building source, Liquid liquid, float amount) {
         Building h = this.host();
         if (h != null) h.handleLiquid(source, liquid, amount);
      }

      @Override
      public Building getLiquidDestination(Building from, Liquid liquid) {
         Building h = this.host();
         return h != null ? h : this;
      }

      @Override
      public void write(Writes write) {
         super.write(write);
         write.i(this.link);
      }

      @Override
      public void read(Reads read, byte revision) {
         super.read(read, revision);
         this.link = read.i();
      }
   }
}

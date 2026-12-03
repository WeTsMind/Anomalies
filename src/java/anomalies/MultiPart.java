package anomalies;

import arc.Core;
import arc.graphics.g2d.TextureRegion;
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
      }

      Building host() {
         if (this.host == null || !this.host.isValid() || this.host.tile.build != this.host) {
            this.host = null;
            Building b = this.link == -1 ? null : Vars.world.build(this.link);
            if (b != null && b.team == this.team && !(b instanceof PartBuild)) this.attach(b);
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
         if (h.block instanceof GenericCrafter) {
            GenericCrafter gc = (GenericCrafter)h.block;
            if (gc.outputLiquids != null) for (LiquidStack s : gc.outputLiquids) this.dumpLiquid(s.liquid, 2.0F);
            if (gc.outputItems != null) for (ItemStack s : gc.outputItems) this.dump(s.item);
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

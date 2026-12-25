package anomalies;

import arc.files.Fi;
import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.Texture;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.graphics.Layer;
import mindustry.type.Item;
import mindustry.world.blocks.production.Drill;

/**
 * A plain spinning 2x2 drill (vanilla Drill: base, -rotator, -top) that mines only the given ores: its tier is the hardest
 * of them, and every other ore it could reach by hardness is blocked (decided in init(), when all items exist).
 * <p>
 * The rotator (a cross) turns, but its light stays put: the half toward the top right corner is always the light colour,
 * the other half the dark one, with the mid colour on the diagonal between them, as drawn in the sprite. For that the
 * rotator is turned into 90 frames (1 degree apart; the cross looks the same every 90 degrees) when the game loads, each
 * shaded again in world space.
 */
public class SpinDrill extends Drill {
   static final Color LIGHT = Color.valueOf("6e7080"), MID = Color.valueOf("4a4b53"), DARK = Color.valueOf("2f2d39");
   static final int FRAMES = 90, COLUMNS = 10;

   final Item[] ores;
   /** the name without the mod prefix: the sprite files' names */
   final String spriteName;
   /** the rotator turned 0..89 degrees, shaded with the light from the top right; null if it could not be made */
   TextureRegion[] frames;

   public SpinDrill(String name, float drillTime, Item... ores) {
      super(name);
      this.ores = ores;
      this.spriteName = name;
      this.size = 2;
      this.drillTime = drillTime;
      this.drawMineItem = false;
      // no water here: a vanilla Drill without a water consumer counts as always boosted and would mine 2.56 times faster
      this.liquidBoostIntensity = 1.0F;
      int max = 0;
      for (Item o : ores) max = Math.max(max, o.hardness);
      this.tier = max;
      this.buildType = SpinDrillBuild::new;
   }

   @Override
   public void init() {
      Seq<Item> allowed = Seq.with(this.ores);
      this.blockedItems = Vars.content.items().select(i -> i.hardness <= this.tier && !allowed.contains(i));
      super.init();
   }

   @Override
   public void load() {
      super.load();
      this.frames = null;
      if (Vars.headless) return;
      try {
         Fi file = this.findSprite(this.spriteName + "-rotator.png");
         if (file == null) return;
         Pixmap src = new Pixmap(file);
         int w = src.width, h = src.height;
         int fw = w + 4, fh = h + 4;
         // the frames in a grid, so the sheet stays well under the largest texture a graphics card takes
         int rows = (FRAMES + COLUMNS - 1) / COLUMNS;
         Pixmap sheet = new Pixmap(fw * COLUMNS, fh * rows);
         float scx = w / 2f, scy = h / 2f, fcx = fw / 2f, fcy = fh / 2f;
         for (int f = 0; f < FRAMES; f++) {
            int ox = f % COLUMNS * fw, oy = f / COLUMNS * fh;
            float cos = Mathf.cosDeg(f), sin = Mathf.sinDeg(f);
            for (int py = 0; py < fh; py++) {
               for (int px = 0; px < fw; px++) {
                  // world-space offset from the centre, y up
                  float dx = px + 0.5f - fcx, dy = fcy - (py + 0.5f);
                  // turn back by the frame's angle to find the pixel of the sprite that lands here
                  float sx = dx * cos + dy * sin, sy = -dx * sin + dy * cos;
                  int ix = (int) Math.floor(scx + sx), iy = (int) Math.floor(scy - sy);
                  if (ix < 0 || iy < 0 || ix >= w || iy >= h || (src.get(ix, iy) & 0xff) == 0) continue;
                  float side = dx + dy;
                  Color c = side > 0.75f ? LIGHT : side < -0.75f ? DARK : MID;
                  sheet.set(ox + px, oy + py, c.rgba());
               }
            }
         }
         src.dispose();
         Texture tex = new Texture(sheet);
         sheet.dispose();
         this.frames = new TextureRegion[FRAMES];
         for (int f = 0; f < FRAMES; f++) this.frames[f] = new TextureRegion(tex, f % COLUMNS * fw, f / COLUMNS * fh, fw, fh);
      } catch (Throwable e) {
         arc.util.Log.err("[Anomalies] could not make the rotator frames of " + this.name, e);
         this.frames = null;
      }
   }

   /** the sprite file inside this mod, wherever it is under sprites/ */
   Fi findSprite(String fileName) {
      mindustry.mod.Mods.LoadedMod mod = Vars.mods.getMod(AnomalyMod.class);
      if (mod == null) return null;
      Seq<Fi> found = mod.root.findAll(f -> f.name().equals(fileName));
      return found.isEmpty() ? null : found.first();
   }

   public class SpinDrillBuild extends DrillBuild {
      @Override
      public void draw() {
         if (SpinDrill.this.frames == null) {
            super.draw();
            return;
         }
         Draw.rect(SpinDrill.this.region, this.x, this.y);
         Draw.z(Layer.blockCracks);
         this.drawDefaultCracks();
         Draw.z(Layer.blockAfterCracks);
         float rot = Mathf.mod(this.timeDrilled * SpinDrill.this.rotateSpeed, 90f);
         Draw.rect(SpinDrill.this.frames[Math.min((int) rot, FRAMES - 1)], this.x, this.y);
         Draw.rect(SpinDrill.this.topRegion, this.x, this.y);
      }
   }
}

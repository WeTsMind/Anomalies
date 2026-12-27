package anomalies;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Interp;
import arc.math.Mathf;
import arc.util.Tmp;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.type.ItemStack;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.consumers.ConsumeLiquid;
import mindustry.world.meta.BuildVisibility;

/**
 * Cutter: a 2x2 item turret fed with gold nuggets. Sprites (cutter_gun.ase / cutter_gun2.ase), all on one 160x160 canvas
 * (4 px = 1 world unit) whose centre is the middle of the head:
 * <ul>
 *    <li>cutter-base.png: the base under the turret;</li>
 *    <li>cutter-head-outline.png: the head's outline, under everything;</li>
 *    <li>cutter-prong-left.png / cutter-prong-right.png: the two barrel prongs with their outline, closed (cut from
 *    cutter-barrel.png). Before it fires they spread apart, each {@link #SPREAD} px outward and forward, as far as in
 *    cutter-barrel-open.png;</li>
 *    <li>cutter.png: the head, on top of the barrel;</li>
 *    <li>cutter-preview.png: the head with the prongs, seen while it is being built; cutter-icon.png: the whole turret for menus.</li>
 * </ul>
 * The turret turns around the middle of the base; its textures sit {@link #LOWER} units behind it. When it fires the whole
 * turret (head, barrel, outline) kicks back. The shell does 100 damage; at the shot, 4 shards fly apart behind it to both
 * sides, 40 damage each. Shells and shards glow in the colour of the ammo.
 */
public class CutterTurret extends ItemTurret {
   /** how far the whole turret kicks back, world units */
   static final float KICK = 3.0F;
   /** ticks the prongs need to spread (and to close again); the turret fires only once they are fully spread */
   static final float OPEN_TIME = 20.0F;
   /** how far each prong moves outward and forward when spread, sprite px */
   static final float SPREAD = 2.0F;
   /** the head and the barrel turn around the middle of the base; their textures sit this much lower (towards the back), world units */
   static final float LOWER = 3.0F;
   TextureRegion barrelRegion, prongLeftRegion, prongRightRegion, headOutlineRegion;

   public CutterTurret(String name) {
      super(name);
      this.size = 2;
      this.health = 700;
      this.requirements(Category.turret, BuildVisibility.shown, ItemStack.with(new Object[]{AnomalyMod.goldNugget, 150, Items.silicon, 50, Items.graphite, 40}));
      this.reload = 75.0F;
      this.range = 185.0F;
      this.rotateSpeed = 6.0F;
      // the whole turret kicks back and comes back in 25 ticks
      this.recoil = KICK;
      this.recoilTime = 25.0F;
      this.shootY = 8.0F; // between the prongs, about half way along them
      this.inaccuracy = 0.0F;
      // the prongs spread while it has a target (or the player holds fire) and close again without one; it fires only
      // when they are fully spread
      this.linearWarmup = true;
      this.shootWarmupSpeed = 1.0F / OPEN_TIME;
      this.minWarmup = 0.999F;
      this.coolant = this.consume(new ConsumeLiquid(Liquids.cryofluid, 0.2F));
      this.targetAir = true;
      this.targetGround = true;
      this.shootSound = ModSounds.cutterShot();

      this.ammo(new Object[]{AnomalyMod.goldNugget, new CutterBullet(6.5F, 100.0F, 40.0F, AnomalyMod.goldNugget.color)});
      this.buildType = () -> new CutterBuild();
   }

   public void load() {
      super.load();
      this.barrelRegion = Core.atlas.find(this.name + "-barrel");
      this.prongLeftRegion = Core.atlas.find(this.name + "-prong-left");
      this.prongRightRegion = Core.atlas.find(this.name + "-prong-right");
      this.headOutlineRegion = Core.atlas.find(this.name + "-head-outline");
      if (Core.atlas.has(this.name + "-icon")) {
         TextureRegion icon = Core.atlas.find(this.name + "-icon");
         this.fullIcon = icon;
         this.uiIcon = icon;
      }
   }

   @Override
   public void drawPlanRegion(mindustry.entities.units.BuildPlan plan, arc.util.Eachable<mindustry.entities.units.BuildPlan> list) {
      TurretPatch.plan(this, plan, LOWER, this.headOutlineRegion, this.prongLeftRegion, this.prongRightRegion);
   }

   public class CutterBuild extends ItemTurret.ItemTurretBuild {
      public CutterBuild() {
         super();
      }

      public void draw() {
         float px = -Mathf.cosDeg(this.rotation) * LOWER, py = -Mathf.sinDeg(this.rotation) * LOWER;
         // the recoil offset (set by the turret's update) moves the whole turret back
         float dx = this.x + px + this.recoilOffset.x, dy = this.y + py + this.recoilOffset.y;
         float rot = this.rotation - 90.0F;
         // how far the prongs are spread: the turret's warmup, smooth both ways
         float spread = Interp.smooth.apply(Mathf.clamp(this.shootWarmup)) * SPREAD * Draw.scl;

         // under the head, on the head's own layer (drawn right before it), so the parts never slip under a neighbour's head:
         // the head outline, then the two prongs
         float z = Draw.z();
         Draw.z(Layer.turret);
         if (CutterTurret.this.headOutlineRegion.found()) Draw.rect(CutterTurret.this.headOutlineRegion, dx, dy, rot);
         if (CutterTurret.this.prongLeftRegion.found() && CutterTurret.this.prongRightRegion.found()) {
            for (int side = -1; side <= 1; side += 2) {
               // sideways (outward) and forward, turned with the turret
               Tmp.v1.set(side * spread, spread).rotate(rot);
               Draw.rect(side < 0 ? CutterTurret.this.prongLeftRegion : CutterTurret.this.prongRightRegion, dx + Tmp.v1.x, dy + Tmp.v1.y, rot);
            }
         } else if (CutterTurret.this.barrelRegion.found()) {
            Draw.rect(CutterTurret.this.barrelRegion, dx, dy, rot);
         }
         Draw.z(z);

         // the head turns around the middle of the base, the texture sits lower than the pivot; no shadow of the tower
         this.recoilOffset.add(px, py);
         TurretPatch.shadowOff();
         super.draw();
         TurretPatch.shadowOn();
         this.recoilOffset.sub(px, py);
      }
   }
}

package anomalies;

import arc.Core;
import arc.Events;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;
import mindustry.ctype.UnlockableContent;
import mindustry.game.EventType;

/**
 * The mod's own tab in the core database. The game puts every block into the tabs of the planets that have its materials, so
 * the mod's blocks were mixed with those of Serpulo and Erekir; here everything of the mod is moved to one tab, and in the
 * "all" tab it gets its own headings. Only the database changes: what can be built on which planet stays as it was.
 *
 * A tab of the database is any content with a name and an icon. This one is taken out of the game's content lists at once,
 * so it is neither shown anywhere else nor written into saves.
 */
public class ModTab extends UnlockableContent {
   static ModTab tab;

   ModTab() {
      super("anomalies-database-tab");
      this.id = Short.MAX_VALUE; // tabs are sorted by id: the last one
      this.alwaysUnlocked = true;
      this.localizedName = Core.bundle.get("anomalies.database-tab", "Anomalies");
   }

   @Override
   public ContentType getContentType() {
      return ContentType.loadout_UNUSED;
   }

   static void register() {
      if (Vars.headless) return;
      apply();
      // the game may still add the planets to the blocks after the mods are initialised
      Events.on(EventType.ClientLoadEvent.class, e -> apply());
   }

   static void apply() {
      if (tab == null) {
         tab = new ModTab();
         Vars.content.removeLast();
      }
      tab.fullIcon = tab.uiIcon = Core.atlas.find("anomalies-database-tab");
      for (Seq<Content> list : Vars.content.getContentMap()) {
         for (Content c : list) {
            if (!(c instanceof UnlockableContent) || !((UnlockableContent)c).name.startsWith("anomalies-")) continue;
            UnlockableContent u = (UnlockableContent)c;
            u.allDatabaseTabs = false;
            u.databaseTabs.clear();
            u.databaseTabs.add(tab);
            u.databaseCategory = "anomalies-" + u.getContentType().name();
         }
      }
   }
}
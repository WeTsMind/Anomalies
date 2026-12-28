package anomalies;

import arc.Events;
import arc.struct.ObjectMap;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.game.EventType;
import mindustry.type.Item;
import mindustry.world.Tile;
import mindustry.world.modules.ItemModule;

/**
 * Polcim and tratat are gone: aquatium and glumite took their place. A save made before that still names them, and the game
 * reads an item it does not know as the first item of its list - copper - and overwrites the real copper count with it.
 * So the old names lead to the new items: a stock of polcim loads as aquatium, one of tratat as glumite.
 * The old ores need nothing: an unknown overlay loads as "no ore".
 */
public class OldItems {
   public static void init() {
      ObjectMap<String, Item> names = Vars.content.getNamesBy(ContentType.item);
      names.put("anomalies-polcim", AnomalyMod.aquatium);
      names.put("anomalies-tratat", AnomalyMod.glumite);
      Events.on(EventType.WorldLoadEvent.class, e -> {
         // over the tiles: containers and other blocks that never update are not in Groups.build
         for (Tile t : Vars.world.tiles) if (t.build != null && t.build.tile == t && t.build.items != null) recount(t.build.items);
      });
   }

   /** a store that held both the old and the new item keeps the new one, but its total counted both */
   static void recount(ItemModule items) {
      int n = Vars.content.items().size, sum = 0;
      int[] had = new int[n];
      for (int i = 0; i < n; i++) sum += had[i] = items.get(i);
      if (sum == items.total()) return;
      items.clear();
      // items().get(i), not content.item(i): while a save loads, the latter still takes the save's own numbers
      for (int i = 0; i < n; i++) if (had[i] != 0) items.add(Vars.content.items().get(i), had[i]);
   }
}
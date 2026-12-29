package anomalies;

import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType.Trigger;

/**
 * The tutorial map (maps/anomalies-tutorial.msav). Its steps are ordinary map objectives, and the last building step turns the
 * waves on by itself; only the anomalies need the mod: they stay off until the player has an Anomaly Hunter, so that they do
 * not tear a beginner's first base apart. The objective raises the flag, this class switches them on.
 */
public class TutorialMap {
   /** the rules tag that marks the map */
   static final String TAG = "anom.tutorial";
   /** the objective flag raised when the hunter is built */
   static final String FLAG = "anomalies-on";

   static void init() {
      Events.run(Trigger.update, TutorialMap::update);
   }

   static void update() {
      if (!Vars.state.isPlaying() || Vars.net.client()) return;
      if (!"1".equals(Vars.state.rules.tags.get(TAG)) || !Vars.state.rules.objectiveFlags.contains(FLAG)) return;
      Vars.state.rules.tags.put(TAG, "done"); // once: afterwards the player may switch the anomalies as they like
      AnomalySettings.setEnabled(true);
   }
}

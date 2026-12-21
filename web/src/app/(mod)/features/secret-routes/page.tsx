import CommandTable from "@/components/CommandTable";
import FeatureArticle from "@/components/FeatureArticle";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.secretRoutes);

export default function SecretRoutesPage() {
  return (
    <FeatureArticle page={featurePages.secretRoutes} heading="Dungeon secret routes" related={[featurePages.dungeons, featurePages.waypoints]}>
      <p>Records your path, warps and secret order for a room, then plays it back whenever that room comes up, in any rotation. No routes ship with the mod: you record your own or import someone else&apos;s. Off by default.</p>

      <h2>What gets recorded</h2>
      <ul>
        <li>Your path, sampled about every 1.5 blocks</li>
        <li>Etherwarps and AOTV teleports of 4 blocks or more</li>
        <li>Chests, levers, wither essence and redstone keys on click</li>
        <li>Item pickups and bat kills</li>
      </ul>
      <p>Pearls, superbooms and stonks aren&apos;t captured. Dungeon Waypoints has marker types for those.</p>
      <p>Leaving the room, entering boss or ending the run saves the recording.</p>

      <h2>Playback</h2>
      <p>Only the current step is drawn: a path line and a box labeled with the step type and number, like &quot;etherwarp 3/7&quot;. The line is hidden by blocks, and the box shows through walls. Warp steps complete on arrival, secret steps when you get the secret. Playback ends at boss entry.</p>
      <p>Secret Pathfinding pauses while a route is active, so the two don&apos;t draw over each other.</p>

      <h2>Commands</h2>
      <CommandTable
        rows={[
          ["/gsm routes", "Status for the current room"],
          ["/gsm routes record", "Start recording, run again to save"],
          ["/gsm routes undo", "Remove the last recorded step"],
          ["/gsm routes skip", "Skip the current step"],
          ["/gsm routes reset", "Restart the room's route"],
          ["/gsm routes toggle", "Turn the room's route on or off"],
          ["/gsm routes clear", "Delete the room's route"],
          ["/gsm routes export", "Copy all routes to the clipboard"],
          ["/gsm routes import", "Import from the clipboard, replacing routes for the same rooms"],
        ]}
      />
      <p>Record, undo, skip, reset and toggle also have keybinds, unbound by default. Colors, line width and step labels are configurable.</p>

      <h2>Format</h2>
      <p>Routes are JSON in the mod&apos;s own format, stored in <code>config/gsm/data/setups/secret-routes.json</code>. Limits are 500 rooms and 200 steps per room. Routes from other mods can&apos;t be imported.</p>
    </FeatureArticle>
  );
}

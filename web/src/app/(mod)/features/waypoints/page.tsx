import CommandTable from "@/components/CommandTable";
import FeatureArticle from "@/components/FeatureArticle";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.waypoints);

export default function WaypointsPage() {
  return (
    <FeatureArticle page={featurePages.waypoints} heading="Waypoints and ordered routes" related={[featurePages.mining, featurePages.secretRoutes]}>
      <p>Saved waypoint groups per island, up to 2,000 points each, managed in <code>/gsm wp edit</code>. Dwarven Mines and Glacite Tunnels share a set. Waypoints is off by default.</p>

      <h2>Import and export</h2>
      <p>Imports are detected from the clipboard. Exports cover the current island.</p>
      <ul>
        <li>Skytils</li>
        <li>Skyblocker, including ordered groups</li>
        <li>Coleweight</li>
        <li>Firmament</li>
      </ul>

      <h2>Ordered routes</h2>
      <p>Shows the current point and a faded next one, advances within 3 blocks (configurable from 1 to 10) and loops. Next, previous and nearest have keybinds. Progress resets when you change world.</p>

      <h2>Chat coordinates</h2>
      <p>Picks up coordinates from party, guild, co-op, private or all chat, per channel. Markers last 60 seconds by default, up to 5 minutes. A path to them can be automatic, on click or off.</p>

      <h2>Navigation</h2>
      <p><code>/gsm nav</code> paths to NPCs, named locations or coordinates. For another island it gives you the warp to click, then picks the path up after you land. It also suggests a warp when that&apos;s faster than walking.</p>

      <h2>Commands</h2>
      <CommandTable
        rows={[
          ["/gsm wp edit", "Waypoint editor"],
          ["/gsm wp here [label]", "Temporary waypoint at your position"],
          ["/gsm wp add <x> <y> <z> [label]", "Temporary waypoint at coordinates"],
          ["/gsm wp import", "Import from the clipboard"],
          ["/gsm wp export [format] [group]", "Export as skytils, skyblocker, coleweight or firmament"],
          ["/gsm wp group save <group>", "Save temporary waypoints as a group"],
          ["/gsm wp group toggle <group>", "Show or hide a group"],
          ["/gsm wp group ordered <group>", "Switch a group between ordered and unordered"],
          ["/gsm wp route next|prev|nearest", "Move along the active route"],
          ["/gsm wp clear", "Clear temporary waypoints, saved groups stay"],
          ["/gsm nav <target>", "Path to an NPC, location or coordinates"],
          ["/gsm nav stop", "Stop navigating"],
        ]}
      />
    </FeatureArticle>
  );
}

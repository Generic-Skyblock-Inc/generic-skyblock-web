import FeatureArticle from "@/components/FeatureArticle";
import FeatureTable from "@/components/FeatureTable";
import { featureCategories } from "@/lib/featureCatalog";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.hud);

const detailed = ["Custom Scoreboard", "Status Bars"];
const widgets = featureCategories.find(({ id }) => id === "hud")?.features.filter(({ name }) => !detailed.includes(name)) ?? [];

export default function HudPage() {
  return (
    <FeatureArticle page={featurePages.hud} heading="HUD editor and custom scoreboard" related={[featurePages.dungeons, featurePages.mining]}>
      <h2>Editor</h2>
      <ul>
        <li><code>/gsm hud</code> opens it</li>
        <li>Drag to move, scroll to scale from 0.5x to 3x, arrow keys to nudge</li>
        <li>Snaps to widgets and a grid, hold <kbd>Shift</kbd> to skip</li>
        <li>Filter by island or enabled, search by name, undo and reset</li>
      </ul>
      <p>Hiding a widget usually keeps the feature behind it running. Hide the mineshaft widget and you still get corpse waypoints.</p>

      <h2>Custom Scoreboard</h2>
      <p>Pick and order the entries: purse, bank, bits, location, pet, power, quiver, powder, slayer, mayor, party and events. Also has a custom title, compact numbers, background, outline and alignment, and can hide with chat, F3 or Tab.</p>

      <h2>Status Bars</h2>
      <p>Separate bars for health, mana, defense, XP, speed and air, each placed on its own. Can hide the vanilla bars and the matching action bar stats.</p>

      <h2>Widgets</h2>
      <FeatureTable rows={widgets} />
      <p>Dungeon, mining, slayer and other HUDs are listed under their own category on the <a href="/features">features page</a>.</p>
    </FeatureArticle>
  );
}

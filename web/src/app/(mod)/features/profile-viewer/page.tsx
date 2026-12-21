import Link from "next/link";
import FeatureArticle from "@/components/FeatureArticle";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.profileViewer);

export default function ProfileViewerPage() {
  return (
    <FeatureArticle page={featurePages.profileViewer} heading="In-game SkyBlock profile viewer" related={[featurePages.dungeons, featurePages.itemList]}>
      <p><code>/gsm pv [name]</code>, a keybind while looking at a player, or right click on a name in chat. No API key needed.</p>

      <h2>Tabs</h2>
      <ul>
        <li><strong>Overview:</strong> 3D player with gear and active pet, plus configurable stats and cards for things like mining and Crimson Isle</li>
        <li><strong>Skills:</strong> levels and XP to next</li>
        <li><strong>Slayers:</strong> XP, bosses and kills per tier</li>
        <li><strong>Dungeons:</strong> Catacombs, classes, secrets, runs and PBs per floor, normal and master mode</li>
        <li><strong>Collections:</strong> amounts and tiers</li>
        <li><strong>Inventory:</strong> armor, equipment, wardrobe, Ender Chest, backpacks, accessories and vault</li>
        <li><strong>Pets:</strong> sorted by rarity, level or name</li>
        <li><strong>Networth:</strong> liquid, items and pets, soulbound split out, and the most valuable items</li>
      </ul>
      <p>The profile dropdown marks co-ops and game modes.</p>

      <h2>Limits</h2>
      <ul>
        <li>Tabs the player has disabled in their API settings say so, and networth excludes what&apos;s hidden.</li>
        <li>Networth is an estimate and won&apos;t match other sites exactly.</li>
        <li>Profiles are cached for 5 minutes. Refresh bypasses the cache in the mod.</li>
        <li>Lookups go through our server. The <Link href="/faq">FAQ</Link> covers what it receives.</li>
      </ul>
    </FeatureArticle>
  );
}

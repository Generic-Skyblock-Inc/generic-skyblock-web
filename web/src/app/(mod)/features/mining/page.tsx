import Link from "next/link";
import FeatureArticle from "@/components/FeatureArticle";
import FeatureTable from "@/components/FeatureTable";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.mining);

export default function MiningPage() {
  return (
    <FeatureArticle page={featurePages.mining} heading="Mining features" related={[featurePages.waypoints, featurePages.hud]}>
      <h2>Crystal Hollows</h2>
      <FeatureTable
        rows={[
          { name: "Crystal Hollows", text: "Map with your position, visited areas, chat coordinates, a death waypoint and a Wishing Compass solver.", on: true },
          { name: "Crystal Nucleus", text: "Crystal status and profit per nucleus run.", on: true },
          { name: "Metal Detector Solver", text: "Finds the treasure in the Mines of Divan.", on: true },
          { name: "Powder Session", text: "Powder rates and chest loot.", on: true },
          { name: "Powder Chests", text: "Highlights treasure chests and the lockpick spot.", on: false },
          { name: "Scatha", text: "Worm alerts and kill tracker.", on: false },
        ]}
      />

      <h2>Dwarven Mines and Glacite</h2>
      <FeatureTable
        rows={[
          { name: "Commissions", text: "Waypoints for Dwarven, Glacite and Hollows commissions. The commission HUD is a separate toggle, off by default.", on: true },
          { name: "Glacite Mineshaft", text: "Shaft type, cave-in timer, shafts since Vanguard, corpse waypoints and corpse profit after key costs.", on: true },
          { name: "Fossil Excavator Solver", text: "Shades tiles by the chance of holding a fossil piece.", on: true },
          { name: "Tunnel Maps", text: "Route through the Glacite Tunnels to a commission or gemstone.", on: false },
          { name: "Cold", text: "Cold HUD, overlay and alert.", on: true },
          { name: "Dark Monolith", text: "Highlights and alerts.", on: true },
        ]}
      />
      <p>Corpse waypoints only appear once you&apos;ve had line of sight. They don&apos;t reveal corpses you haven&apos;t seen.</p>

      <h2>Forge, HOTM and trackers</h2>
      <FeatureTable
        rows={[
          { name: "Forge", text: "Slot timers and ready reminders with a warp link.", on: true },
          { name: "HOTM", text: "Perk highlights and powder costs in the menu.", on: true },
          { name: "Mining Events", text: "Event timers, raffle, ghast pings and Sky Mall.", on: true },
          { name: "Dwarven Solvers", text: "Fetchur and Puzzler.", on: true },
          { name: "Pickaxe Ability", text: "Ability cooldown and drill fuel.", on: false },
          { name: "Gemstone Money Tracker", text: "Coins per hour from gemstones.", on: false },
        ]}
      />
      <p>Gemstone routes from Coleweight, Skytils, Skyblocker and Firmament import through <Link href="/features/waypoints">Waypoints</Link>.</p>
    </FeatureArticle>
  );
}

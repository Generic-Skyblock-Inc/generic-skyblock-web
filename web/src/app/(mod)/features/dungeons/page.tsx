import FeatureArticle from "@/components/FeatureArticle";
import FeatureTable from "@/components/FeatureTable";
import { featureMetadata, featurePages } from "@/lib/featurePages";

export const metadata = featureMetadata(featurePages.dungeons);

export default function DungeonsPage() {
  return (
    <FeatureArticle page={featurePages.dungeons} heading="Dungeon map, solvers and score" related={[featurePages.secretRoutes, featurePages.profileViewer]}>
      <h2>Map and score</h2>
      <FeatureTable
        rows={[
          { name: "Dungeon Map", text: "Rooms, doors, checkmarks, player heads, room names and secrets, with score, crypts and deaths underneath. Shows player names while you hold a leap.", on: true },
          { name: "Dungeon Score", text: "Skill, explore, speed and bonus split out, with mimic, prince, crypts and alerts at 270 and 300.", on: false },
          { name: "Run Timer", text: "Blood open, blood clear, boss entry and F7 phase splits against your floor PB.", on: false },
          { name: "Dungeon Run Tracker", text: "Run history and profit per hour, opened with /gsm runs.", on: false },
        ]}
      />

      <h2>Solvers</h2>
      <FeatureTable
        rows={[
          { name: "Puzzle Solvers", text: "Water Board, Teleport Maze, Creeper Beams, Boulder, Ice Fill, Ice Path, Blaze, Tic Tac Toe, Three Weirdos and Quiz.", on: true },
          { name: "Terminal Solvers", text: "Correct Panes, Change Colors, Click in Order, Starts With, Select All and Melody.", on: true },
          { name: "Device Solvers", text: "Simon Says, Arrow Align, Arrows Device and Lights On.", on: true },
          { name: "Terminal Progress", text: "Terminals, devices and levers left in the section, plus a closed gate highlight.", on: true },
          { name: "Terminal Times", text: "Solve times, section splits and PBs.", on: false },
          { name: "Puzzle Timers", text: "Puzzle times and PBs.", on: false },
        ]}
      />

      <h2>Secrets</h2>
      <FeatureTable
        rows={[
          { name: "Secret Waypoints", text: "Chests, items, levers, bats, wither essence and redstone keys, removed as you get them. Through walls except for bats. Fairy souls optional.", on: true },
          { name: "Secret Clicks", text: "Chime and box on every secret you click.", on: true },
          { name: "Secret Pathfinding", text: "Path to the nearest secret you're missing.", on: false },
          { name: "Secret Routes", text: "Your own recorded routes per room.", on: false },
          { name: "Dungeon Waypoints", text: "Custom room waypoints through /gsm dwp, including pearl, superboom and stonk markers. Imports from the clipboard or a URL.", on: false },
        ]}
      />

      <h2>Profit</h2>
      <p>Dungeon Chest Profit prices reward chests at lowest BIN or a 1, 3 or 7 day average. In Croesus it marks opened runs and totals what&apos;s unclaimed. The Kismet check compares your expected reroll profit, 5M by default, minus the feather&apos;s price against the chest you have.</p>

      <h2>Party</h2>
      <FeatureTable
        rows={[
          { name: "Party Finder", text: "Marks joinable parties and ones missing your class, and prints stats for anyone who joins yours.", on: true },
          { name: "Spirit Leap", text: "Leap menu with keys 1-4, class keys, class sorting and a door opener mark. Can also leap from the map.", on: false },
        ]}
      />

      <p>Floor bosses, Wither Dragons, King Relics, Blood Camp and the rest are in the <a href="/features#dungeons">full dungeon list</a>.</p>
    </FeatureArticle>
  );
}

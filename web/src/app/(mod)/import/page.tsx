import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Import Your SkyHanni, Skyblocker or Odin Config",
  description:
    "Move your Hypixel SkyBlock mod setup to Generic Skyblock Mod. Imports settings and HUD positions from SkyHanni, Skyblocker, Odin and seven other mods.",
  alternates: { canonical: "/import" },
};

const sources = [
  {
    name: "SkyHanni",
    paths: ["config/skyhanni/config.json"],
    carries: "Settings and HUD positions.",
  },
  {
    name: "Skyblocker",
    paths: ["config/skyblocker.json", "config/skyblocker"],
    carries:
      "Settings, HUD positions, shortcuts, hotkeys, waypoints, chat rules and status bars. Only the first three chat rules of each kind carry over.",
  },
  {
    name: "Odin",
    paths: ["config/odin/odin-config.json"],
    carries: "Settings, HUD positions and command keybinds.",
  },
  {
    name: "NoammAddons",
    paths: ["config/NoammAddons"],
    carries: "Settings, HUD positions and command shortcuts.",
  },
  {
    name: "NoFrills",
    paths: ["config/NoFrills/Configuration.json"],
    carries: "Settings, HUD positions, shortcuts, hotkeys and inventory buttons.",
  },
  {
    name: "Firmament",
    paths: ["config/firmament"],
    carries: "Settings, HUD positions, macros and inventory buttons. Drop in the whole folder, each feature has its own file.",
  },
  {
    name: "SkyOcean",
    paths: ["config/skyocean"],
    carries: "Settings, overlay positions, hotkeys and inventory buttons.",
  },
  {
    name: "Feesh",
    paths: ["config/feesh"],
    carries: "Settings, HUD positions and how each tracker is shown.",
  },
  {
    name: "SkyblockAddons",
    paths: ["config/skyblockaddons/configurations.json"],
    carries: "Settings, colors and HUD positions.",
  },
  {
    name: "SBO",
    paths: ["config/sbo"],
    carries: "Settings and HUD positions.",
  },
];

export default function ImportPage() {
  return (
    <article className="prose">
      <h1>Import your config from another SkyBlock mod</h1>
      <p>
        <code>/gsm config import</code> reads the configs of ten other SkyBlock mods and converts
        what has a match.
      </p>

      <ul>
        <li>Scans your current instance. Drop files, folders or zips on the window for other instances.</li>
        <li>Only imports what was on in the old mod, and leaves the rest of your settings alone.</li>
        <li>Lists the settings that have no match, per mod.</li>
        <li>Can turn off the features it took over in the old mod. That&apos;s opt-in.</li>
        <li><code>/gsm config undo</code> reverts the import in the same session.</li>
      </ul>

      <h2>Supported mods</h2>
      <p>Paths are relative to your instance folder.</p>
      {sources.map(({ name, paths, carries }) => (
        <section key={name}>
          <h3>{name}</h3>
          <p>{carries}</p>
          {paths.map((path) => <p key={path}><code>{path}</code></p>)}
        </section>
      ))}
    </article>
  );
}

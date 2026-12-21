import type { Metadata } from "next";

export interface FeaturePage {
  slug: string;
  name: string;
  title: string;
  summary: string;
  description: string;
}

export const featurePages = {
  dungeons: {
    slug: "dungeons",
    name: "Dungeons",
    title: "SkyBlock Dungeon Map, Solvers and Score",
    summary: "Live map with score, ten puzzle solvers, all six F7 terminals, secret waypoints and chest profit.",
    description:
      "Dungeon map with score, puzzle and F7 terminal solvers, secret waypoints, Croesus chest profit and floor splits for Hypixel SkyBlock on Fabric 26.2 and 26.3.",
  },
  secretRoutes: {
    slug: "secret-routes",
    name: "Secret Routes",
    title: "SkyBlock Dungeon Secret Routes",
    summary: "Record your own route per room and play it back in any rotation.",
    description:
      "Record your own dungeon secret routes in Hypixel SkyBlock and play them back step by step. Includes every /gsm routes command and how to share routes.",
  },
  waypoints: {
    slug: "waypoints",
    name: "Waypoints",
    title: "SkyBlock Waypoints and Ordered Routes",
    summary: "Waypoint groups per island, ordered routes, chat coordinates and a path to any NPC.",
    description:
      "Waypoint groups and ordered routes for Hypixel SkyBlock. Imports from Skytils, Skyblocker, Coleweight and Firmament, and exports back to all four.",
  },
  profileViewer: {
    slug: "profile-viewer",
    name: "Profile Viewer",
    title: "In-Game SkyBlock Profile Viewer",
    summary: "Skills, slayers, dungeons, inventories, pets and networth with /gsm pv.",
    description:
      "Look up any Hypixel SkyBlock profile in game with /gsm pv. Shows skills, slayers, dungeons, collections, inventories, pets and networth, with no API key needed.",
  },
  itemList: {
    slug: "item-list",
    name: "Item List and Storage",
    title: "SkyBlock Item List, Recipes and Storage",
    summary: "Recipes and usages for SkyBlock items, a storage overlay, wardrobe keys and slot locking.",
    description:
      "NEU-style item list for Fabric 26.2 and 26.3, with recipes, usages, search syntax, a storage overlay, wardrobe keybinds, slot locking and item protection.",
  },
  mining: {
    slug: "mining",
    name: "Mining",
    title: "SkyBlock Mining: Hollows, Glacite, Fossils",
    summary: "Crystal Hollows map, commission waypoints, powder tracking, mineshafts and a fossil solver.",
    description:
      "Mining features for Hypixel SkyBlock: Crystal Hollows map, commission waypoints, powder and forge tracking, Glacite Mineshaft corpses and a fossil excavator solver.",
  },
  hud: {
    slug: "hud",
    name: "HUD and Scoreboard",
    title: "SkyBlock HUD Editor and Custom Scoreboard",
    summary: "Drag and drop HUD editor, custom scoreboard, status bars and 21 more widgets.",
    description:
      "Customize your Hypixel SkyBlock HUD: a drag and drop editor, custom scoreboard, status bars, item cooldowns, reminders and more for Fabric 26.2 and 26.3.",
  },
} satisfies Record<string, FeaturePage>;

export const featurePageList: FeaturePage[] = Object.values(featurePages);

export function featurePath({ slug }: FeaturePage) {
  return `/features/${slug}`;
}

export function featureMetadata(page: FeaturePage): Metadata {
  return {
    title: page.title,
    description: page.description,
    alternates: { canonical: featurePath(page) },
  };
}

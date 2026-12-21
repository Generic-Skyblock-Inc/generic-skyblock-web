import type { Metadata } from "next";
import { modRepository } from "@/lib/releases";

export const metadata: Metadata = {
  title: "Privacy Policy",
  alternates: { canonical: "/privacy" },
};

export default function PrivacyPage() {
  return (
    <article className="prose">
      <h1>Privacy Policy</h1>
      <p>Generic Skyblock Mod has no accounts, tracking, analytics, or telemetry.</p>

      <h2>What stays on your machine</h2>
      <p>Your configs, HUD layout, waypoints, aliases, and routes are stored locally on your machine.</p>

      <h2>Update checks</h2>
      <p>
        The mod checks for updates by fetching public release metadata from genericskyblockmod.com,
        with GitHub as a fallback. Automatic updates are off by default. If you enable them, the mod
        downloads update JARs directly from GitHub.
      </p>

      <h2>Lookups</h2>
      <p>
        Prices and item data come from public sources such as Hypixel and the NotEnoughUpdates (NEU)
        repository, and from genericskyblockmod.com.
      </p>
      <p>
        Player lookups go through genericskyblockmod.com. Before the first one, the mod confirms your
        Minecraft account with Mojang. Your access token is sent to Mojang only. Our server receives
        your username, a one-time code, and the name of the player you look up. Lookups happen when you
        open a profile, and when the Party Finder shows stats for a player who joins your party.
      </p>

      <h2>Questions</h2>
      <p>Open an issue on <a href={`${modRepository}/issues`}>GitHub</a>.</p>
    </article>
  );
}

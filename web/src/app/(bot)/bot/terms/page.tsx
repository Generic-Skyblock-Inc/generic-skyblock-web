import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Terms of Service",
  alternates: { canonical: "/terms" },
};

export default function TermsPage() {
  return (
    <article className="prose">
      <h1>Terms of Service</h1>
      <p className="date">Last updated: <time dateTime="2026-11-03">November 3, 2026</time></p>

      <p>These terms apply to your use of Generic Skyblock Bot (“the bot”) on Discord. By adding the bot to a server or using its commands, you agree to them.</p>

      <h2>What the bot does</h2>
      <p>The bot shows publicly available Hypixel SkyBlock statistics for Minecraft players, such as skills, networth, dungeons, slayers and mining progress.</p>

      <h2>Acceptable use</h2>
      <ul>
        <li>Follow Discord's <a href="https://discord.com/terms">Terms of Service</a> and <a href="https://discord.com/guidelines">Community Guidelines</a>.</li>
        <li>Don't spam commands, automate requests, or try to overload, break or reverse engineer the bot or the services it relies on.</li>
        <li>Don't use the bot to harass, stalk or target other players.</li>
      </ul>
      <p>We may block users or servers that break these rules.</p>

      <h2>No warranty</h2>
      <p>The bot is provided “as is”, for free, without any guarantees. Stats, prices and networth values are estimates based on third-party data and can be wrong, outdated or unavailable. Don't rely on them for trades or other decisions. The bot may change, go offline or be discontinued at any time.</p>

      <h2>Liability</h2>
      <p>To the extent allowed by law, we are not liable for any loss or damage resulting from your use of the bot.</p>

      <h2>Third parties</h2>
      <p>The bot is not affiliated with or endorsed by Hypixel, Mojang, Microsoft or Discord. Minecraft and Hypixel SkyBlock names, items and textures belong to their respective owners.</p>

      <h2>Changes</h2>
      <p>We may update these terms. Continuing to use the bot after a change means you accept the updated terms.</p>

      <h2>Contact</h2>
      <p>Questions or problems? Open an issue on <a href="https://github.com/Generic-Skyblock-Inc/generic-skyblock-bot/issues">GitHub</a>.</p>
    </article>
  );
}

import type { Metadata } from "next";
import Link from "next/link";
import { modRepository } from "@/lib/releases";
import { discordInvite } from "@/lib/site";

export const metadata: Metadata = {
  title: "FAQ: Safety, Hypixel Rules and Updates",
  description:
    "Whether Generic Skyblock Mod is allowed on Hypixel, what it does with your Minecraft session, what data it sends, and how updates are verified.",
  alternates: { canonical: "/faq" },
};

export default function FaqPage() {
  return (
    <article className="prose">
      <h1>FAQ</h1>

      <h2>Is it allowed on Hypixel?</h2>
      <p>Hypixel doesn&apos;t approve individual mods, and all of them are <a href="https://support.hypixel.net/hc/en-us/articles/6472550754962/">use at your own risk</a>. There&apos;s no movement, aim, mining or combat automation in this one.</p>
      <p>Auto Requeue, Auto GG, Party Commands and party chat announcements can send commands or chat without a key press. All of them are off by default.</p>

      <h2>Does it touch my session token?</h2>
      <p>Yes, for player lookups. The mod does the same Mojang session check as joining a server, so our API knows the request comes from a real account. The token goes to Mojang and never to us. We receive your username, a one-time code and the name you looked up.</p>
      <p>Lookups run when you open a profile and when Party Finder prints stats for someone joining your party. Both can be turned off. The code is in <a href={`${modRepository}/blob/main/src/main/kotlin/dev/gsm/core/net/GsmSessionAuth.kt`}>GsmSessionAuth.kt</a>.</p>

      <h2>What else does it connect to?</h2>
      <p>Mainly Hypixel for prices, GitHub for item data, our site for prices and update checks, and Maven Central once for the menu&apos;s rendering library. No analytics or telemetry. More in the <Link href="/privacy">privacy policy</Link>.</p>

      <h2>How do I check a download?</h2>
      <p>Compare it with the SHA-256 on the <Link href="/releases">releases page</Link>. Official JARs are only here and on <a href={`${modRepository}/releases`}>GitHub</a>, or you can build it from source.</p>

      <h2>Does it update itself?</h2>
      <p>Only if you turn that on. By default it tells you once when there&apos;s a new version. Automatic updates check the SHA-256 and install when you close the game.</p>

      <h2>Does it work alongside SkyHanni, Skyblocker or Odin?</h2>
      <p>Turn off overlapping features on one side or you&apos;ll get everything twice. The <Link href="/import">config import</Link> can do that for you.</p>

      <h2>Will there be a 1.8.9 or Forge version?</h2>
      <p>It&apos;s Fabric only, for 26.2 and 26.3.</p>

      <h2>Bugs and requests</h2>
      <p><a href={`${modRepository}/issues`}>GitHub issues</a> or <a href={discordInvite}>Discord</a>.</p>
    </article>
  );
}

import type { Metadata } from "next";
import { headers } from "next/headers";
import { botPaths, botRepository } from "@/lib/site";

export const metadata: Metadata = { alternates: { canonical: "/" } };

export default async function BotPage() {
  const paths = botPaths((await headers()).get("host"));

  return (
    <div className="hero">
      <h1>Generic Skyblock Bot</h1>
      <p>Look up Hypixel SkyBlock player stats, progression, and networth from Discord.</p>
      <div className="actions">
        <a className="button button-primary" href={botRepository}>GitHub</a>
        <a className="button" href={paths.terms}>Terms</a>
        <a className="button" href={paths.privacy}>Privacy</a>
      </div>
    </div>
  );
}

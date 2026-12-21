import type { Metadata } from "next";
import { headers } from "next/headers";
import SiteShell from "@/components/SiteShell";
import { modRepository } from "@/lib/releases";
import { discordInvite, modOrigin, siteLinks } from "@/lib/site";

export const metadata: Metadata = {
  metadataBase: new URL(modOrigin),
  title: {
    default: "Generic Skyblock Mod for Hypixel SkyBlock | Fabric 26.2 and 26.3",
    template: "%s | Generic Skyblock Mod",
  },
  description:
    "Open-source Fabric mod for Hypixel SkyBlock on Minecraft 26.2 and 26.3, with dungeon solvers, waypoints, HUD widgets, trackers and a profile viewer.",
  openGraph: { type: "website", siteName: "Generic Skyblock Mod" },
};

export default async function ModLayout({ children }: { children: React.ReactNode }) {
  const links = siteLinks((await headers()).get("host"));

  return (
    <SiteShell
      brand="Generic Skyblock Mod"
      brandHref="/"
      nav={[
        { label: "Features", href: "/features", internal: true },
        { label: "Releases", href: "/releases", internal: true },
        { label: "FAQ", href: "/faq", internal: true },
        { label: "Bot", href: links.botHome },
        { label: "GitHub", href: modRepository },
        { label: "Discord", href: discordInvite },
      ]}
      disclaimer="Not affiliated with Hypixel, Mojang, or Microsoft."
      footerLinks={[
        { label: "Import", href: "/import", internal: true },
        { label: "Privacy", href: "/privacy", internal: true },
        { label: "GitHub", href: modRepository },
      ]}
    >
      {children}
    </SiteShell>
  );
}

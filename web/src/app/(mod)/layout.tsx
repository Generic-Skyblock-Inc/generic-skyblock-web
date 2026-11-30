import type { Metadata } from "next";
import { headers } from "next/headers";
import SiteShell from "@/components/SiteShell";
import { modRepository } from "@/lib/releases";
import { siteLinks } from "@/lib/site";

export const metadata: Metadata = {
  title: { default: "Generic Skyblock Mod", template: "%s · Generic Skyblock Mod" },
  description: "Open-source Fabric mod for Hypixel SkyBlock on Minecraft 26.2 and 26.3.",
};

export default async function ModLayout({ children }: { children: React.ReactNode }) {
  const links = siteLinks((await headers()).get("host"));

  return (
    <SiteShell
      brand="Generic Skyblock Mod"
      brandHref="/"
      nav={[
        { label: "Releases", href: "/releases", internal: true },
        { label: "Bot", href: links.botHome },
        { label: "GitHub", href: modRepository },
      ]}
      disclaimer="Not affiliated with Hypixel, Mojang, or Microsoft."
      footerLinks={[
        { label: "Privacy", href: "/privacy", internal: true },
        { label: "GitHub", href: modRepository },
      ]}
    >
      {children}
    </SiteShell>
  );
}

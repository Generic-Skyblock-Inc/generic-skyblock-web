import type { Metadata } from "next";
import { headers } from "next/headers";
import SiteShell from "@/components/SiteShell";
import { botOrigin, botPaths, botRepository, siteLinks } from "@/lib/site";

export const metadata: Metadata = {
  metadataBase: new URL(botOrigin),
  title: {
    default: "Generic Skyblock Bot | Hypixel SkyBlock Stats for Discord",
    template: "%s | Generic Skyblock Bot",
  },
  description: "Look up Hypixel SkyBlock player stats, progression, and networth from Discord.",
};

export default async function BotLayout({ children }: { children: React.ReactNode }) {
  const host = (await headers()).get("host");
  const links = siteLinks(host);
  const paths = botPaths(host);

  return (
    <SiteShell
      brand="Generic Skyblock Bot"
      brandHref={paths.home}
      nav={[
        { label: "Client", href: links.modHome },
        { label: "Terms", href: paths.terms },
        { label: "Privacy", href: paths.privacy },
        { label: "GitHub", href: botRepository },
      ]}
      disclaimer="Not affiliated with Hypixel, Mojang, Microsoft, or Discord."
      footerLinks={[
        { label: "Terms", href: paths.terms },
        { label: "Privacy", href: paths.privacy },
        { label: "MIT License", href: `${botRepository}/blob/main/LICENSE` },
      ]}
    >
      {children}
    </SiteShell>
  );
}

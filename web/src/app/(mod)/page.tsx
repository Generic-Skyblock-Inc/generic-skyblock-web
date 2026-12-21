import type { Metadata } from "next";
import Link from "next/link";
import DownloadPrompt from "@/components/DownloadPrompt";
import JsonLd from "@/components/JsonLd";
import { featureCount } from "@/lib/featureCatalog";
import { featurePageList, featurePath } from "@/lib/featurePages";
import { formatBytes, getReleases, modRepository } from "@/lib/releases";
import { discordInvite, modOrigin } from "@/lib/site";

export const metadata: Metadata = { alternates: { canonical: "/" } };
export const dynamic = "force-dynamic";

const structuredData = {
  "@context": "https://schema.org",
  "@graph": [
    { "@type": "WebSite", name: "Generic Skyblock Mod", url: `${modOrigin}/` },
    {
      "@type": "SoftwareApplication",
      name: "Generic Skyblock Mod",
      url: `${modOrigin}/`,
      applicationCategory: "GameApplication",
      operatingSystem: "Windows, macOS, Linux",
      description: "Open-source Fabric mod for Hypixel SkyBlock on Minecraft 26.2 and 26.3.",
      offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
      sameAs: [modRepository, discordInvite],
    },
  ],
};

export default async function HomePage() {
  const [latest] = await getReleases();
  const releasesUrl = `${modRepository}/releases`;
  const options = ["26.2", "26.3"].map((version) => {
    const file = latest?.files.find((file) => file.mcVersion === version);

    return {
      version,
      href: file?.downloadUrl ?? `${releasesUrl}/latest`,
      subtitle: file ? formatBytes(file.size) : "Latest on GitHub",
    };
  });

  return (
    <div className="hero">
      <JsonLd data={structuredData} />
      <h1>Generic Skyblock Mod</h1>
      <p>Open-source Fabric mod for Hypixel SkyBlock on Minecraft 26.2 and 26.3.</p>
      <div className="actions">
        <DownloadPrompt tag={latest?.tag} options={options} releasesUrl={releasesUrl} />
        <a className="button" href={modRepository}>GitHub</a>
        <Link className="button" href="/releases">Releases</Link>
      </div>

      <section className="install">
        <h2>Features</h2>
        <p>{featureCount} features, each with its own toggle. About half are on by default.</p>
        <div className="feature-grid">
          {featurePageList.map((page) => (
            <div key={page.slug}>
              <h3><Link href={featurePath(page)}>{page.name}</Link></h3>
              <p>{page.summary}</p>
            </div>
          ))}
          <div>
            <h3><Link href="/features">Full Feature List</Link></h3>
            <p>Kuudra, farming, fishing, slayers, events, economy, chat and more.</p>
          </div>
        </div>
      </section>

      <section className="install">
        <h2>Coming from another mod</h2>
        <p>
          <code>/gsm config import</code> brings over your setup from SkyHanni, Skyblocker, Odin and
          seven other mods. <Link href="/import">See what gets imported</Link>.
        </p>
      </section>

      <section className="install">
        <h2>Install</h2>
        <ol>
          <li>
            Install <a href="https://fabricmc.net/use/installer/">Fabric Loader</a> 0.19.5 or newer for
            Minecraft 26.2 or 26.3. Java 25 or newer is required.
          </li>
          <li>
            Add <a href="https://modrinth.com/mod/fabric-api">Fabric API</a> and{" "}
            <a href="https://modrinth.com/mod/fabric-language-kotlin">Fabric Language Kotlin</a>.
          </li>
          <li>Drop the matching JAR into your <code>mods</code> folder.</li>
          <li>Open the menu with <kbd>Right Shift</kbd> or <code>/gsm</code>.</li>
        </ol>
      </section>
    </div>
  );
}

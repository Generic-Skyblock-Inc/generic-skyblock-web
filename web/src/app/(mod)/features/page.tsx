import type { Metadata } from "next";
import Link from "next/link";
import FeatureTable from "@/components/FeatureTable";
import { featureCategories, featureCount } from "@/lib/featureCatalog";
import { featurePageList, featurePath } from "@/lib/featurePages";

export const metadata: Metadata = {
  title: `All ${featureCount} Hypixel SkyBlock Features`,
  description: `Full feature list for Generic Skyblock Mod: ${featureCount} Hypixel SkyBlock features for dungeons, Kuudra, mining, farming, fishing, slayers, economy and HUD, with defaults.`,
  alternates: { canonical: "/features" },
};

export default function FeaturesPage() {
  return (
    <article className="prose">
      <h1>Features</h1>
      <p>All {featureCount} features and whether they&apos;re on by default. Each one can be turned on or off separately in <code>/gsm</code>.</p>

      <h2>In detail</h2>
      <ul>
        {featurePageList.map((page) => (
          <li key={page.slug}><Link href={featurePath(page)}>{page.name}</Link>: {page.summary}</li>
        ))}
        <li><Link href="/import">Config Import</Link>: Bring your setup over from ten other mods.</li>
      </ul>

      <h2>Full list</h2>
      <nav className="category-links" aria-label="Feature categories">
        {featureCategories.map(({ id, name }) => <a key={id} href={`#${id}`}>{name}</a>)}
      </nav>
      {featureCategories.map(({ id, name, features }) => (
        <section key={id} id={id}>
          <h3>{name}</h3>
          <FeatureTable rows={features} />
        </section>
      ))}
    </article>
  );
}

import Link from "next/link";
import DownloadPrompt from "@/components/DownloadPrompt";
import { formatBytes, getReleases, modRepository } from "@/lib/releases";

export const dynamic = "force-dynamic";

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
      <h1>Generic Skyblock Mod</h1>
      <p>Open-source Fabric mod for Hypixel SkyBlock on Minecraft 26.2 and 26.3.</p>
      <div className="actions">
        <DownloadPrompt tag={latest?.tag} options={options} releasesUrl={releasesUrl} />
        <a className="button" href={modRepository}>GitHub</a>
        <Link className="button" href="/releases">Releases</Link>
      </div>

      <section className="install">
        <h2>Install</h2>
        <ol>
          <li>Install Fabric Loader, Fabric API, and Fabric Language Kotlin for Minecraft 26.2 or 26.3.</li>
          <li>Drop the matching JAR into your <code>mods</code> folder.</li>
          <li>Open the menu with <kbd>Right Shift</kbd> or <code>/gsm</code>.</li>
        </ol>
      </section>
    </div>
  );
}

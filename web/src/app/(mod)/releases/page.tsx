import type { Metadata } from "next";
import { ReleaseNotes } from "@/components/ReleaseNotes";
import { formatBytes, formatDate, getReleases, modRepository } from "@/lib/releases";

export const metadata: Metadata = {
  title: "Releases and Downloads",
  description: "Download Generic Skyblock Mod for Minecraft 26.2 and 26.3, with release notes and SHA-256 checksums.",
  alternates: { canonical: "/releases" },
};
export const dynamic = "force-dynamic";

export default async function ReleasesPage() {
  const releases = await getReleases();

  return (
    <>
      <h1>Mod releases</h1>
      <p>Download the Fabric JAR that matches your Minecraft version.</p>
      <p><a href={`${modRepository}/releases`}>Releases on GitHub ↗</a></p>

      {releases.length === 0 ? (
        <p>No releases are available here right now.</p>
      ) : (
        <div className="release-list">
          {releases.map((release) => {
            const date = formatDate(release.publishedAt);

            return (
              <article className="release" key={release.tag}>
                <header className="release-header">
                  <h2><a href={release.url}>{release.tag}</a></h2>
                  {date && <time dateTime={release.publishedAt}>{date}</time>}
                </header>
                <ul className="release-files">
                  {release.files.map((file) => (
                    <li key={file.name}>
                      <a className="button" href={file.downloadUrl}>
                        Minecraft {file.mcVersion} <span className="file-size">{formatBytes(file.size)}</span>
                      </a>
                      {file.sha256 && (
                        <details className="checksum">
                          <summary>SHA-256 for {file.name}</summary>
                          <code>{file.sha256}</code>
                        </details>
                      )}
                    </li>
                  ))}
                </ul>
                <ReleaseNotes notes={release.notes} />
              </article>
            );
          })}
        </div>
      )}
    </>
  );
}

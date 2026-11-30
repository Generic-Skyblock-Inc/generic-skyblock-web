export interface ReleaseArtifact {
  mcVersion: string;
  name: string;
  downloadUrl: string;
  size: number;
  sha256?: string;
}

export interface ReleaseInfo {
  version: string;
  tag: string;
  url: string;
  notes: string;
  publishedAt: string;
  files: ReleaseArtifact[];
}

interface GitHubAsset {
  name: string;
  size: number;
  browser_download_url: string;
  digest?: string | null;
}

interface GitHubRelease {
  tag_name: string;
  html_url: string;
  body: string | null;
  draft: boolean;
  prerelease: boolean;
  published_at: string | null;
  assets: GitHubAsset[];
}

export const modRepository = "https://github.com/Generic-Skyblock-Incorporated/generic-skyblock-mod";

const backendUrl = process.env.BACKEND_URL || "http://127.0.0.1:8085";
const githubReleasesUrl = "https://api.github.com/repos/Generic-Skyblock-Incorporated/generic-skyblock-mod/releases";
const jarPattern = /^gsm-([0-9]+(?:\.[0-9]+)*)-.*\.jar$/;

function isReleaseArtifact(value: unknown): value is ReleaseArtifact {
  if (!value || typeof value !== "object") return false;
  const item = value as Record<string, unknown>;
  return (
    typeof item.mcVersion === "string" &&
    typeof item.name === "string" &&
    typeof item.downloadUrl === "string" &&
    typeof item.size === "number" &&
    Number.isFinite(item.size) &&
    (item.sha256 === undefined || typeof item.sha256 === "string")
  );
}

function isReleaseInfo(value: unknown): value is ReleaseInfo {
  if (!value || typeof value !== "object") return false;
  const item = value as Record<string, unknown>;
  return (
    typeof item.version === "string" &&
    typeof item.tag === "string" &&
    typeof item.url === "string" &&
    typeof item.notes === "string" &&
    typeof item.publishedAt === "string" &&
    Array.isArray(item.files) &&
    item.files.every(isReleaseArtifact)
  );
}

function normalizeRelease(release: ReleaseInfo): ReleaseInfo {
  return {
    ...release,
    files: [...release.files].sort((a, b) =>
      a.mcVersion.localeCompare(b.mcVersion, "en", { numeric: true }),
    ),
  };
}

async function getCachedReleases(): Promise<ReleaseInfo[]> {
  try {
    const response = await fetch(`${backendUrl}/api/releases`, {
      next: { revalidate: 60 },
      signal: AbortSignal.timeout(4000),
    });
    if (!response.ok) return [];
    const releases: unknown = await response.json();
    if (!Array.isArray(releases)) return [];
    return releases.filter(isReleaseInfo).map(normalizeRelease);
  } catch {
    return [];
  }
}

async function getGitHubReleases(): Promise<ReleaseInfo[]> {
  const releases: ReleaseInfo[] = [];
  const signal = AbortSignal.timeout(6000);

  try {
    for (let page = 1; page <= 5; page++) {
      const response = await fetch(`${githubReleasesUrl}?per_page=100&page=${page}`, {
        headers: { Accept: "application/vnd.github+json" },
        next: { revalidate: 120 },
        signal,
      });
      if (!response.ok) break;

      const entries: unknown = await response.json();
      if (!Array.isArray(entries)) break;

      for (const entry of entries as GitHubRelease[]) {
        if (!entry || entry.draft || entry.prerelease || !entry.published_at) continue;
        const files = (entry.assets ?? []).flatMap((asset): ReleaseArtifact[] => {
          const match = jarPattern.exec(asset.name);
          if (!match) return [];
          return [{
            mcVersion: match[1],
            name: asset.name,
            downloadUrl: asset.browser_download_url,
            size: asset.size,
            sha256: /^sha256:([a-f0-9]{64})$/i.exec(asset.digest ?? "")?.[1],
          }];
        }).sort((a, b) => a.mcVersion.localeCompare(b.mcVersion, "en", { numeric: true }));

        releases.push({
          version: entry.tag_name.replace(/^v/, ""),
          tag: entry.tag_name,
          url: entry.html_url,
          notes: (entry.body ?? "").trim(),
          publishedAt: entry.published_at,
          files,
        });
      }

      if (!response.headers.get("link")?.includes('rel="next"')) break;
    }
  } catch {
    return releases;
  }
  return releases;
}

export async function getReleases(): Promise<ReleaseInfo[]> {
  const cached = await getCachedReleases();
  if (cached.length > 0) {
    return [...cached].sort((a, b) => b.publishedAt.localeCompare(a.publishedAt));
  }
  const published = await getGitHubReleases();
  return [...published].sort((a, b) => b.publishedAt.localeCompare(a.publishedAt));
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  const mb = bytes / (1024 * 1024);
  if (mb >= 1) return `${mb.toFixed(1)} MB`;
  return `${Math.round(bytes / 1024)} KB`;
}

export function formatDate(iso: string): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleDateString("en-US", {
    timeZone: "UTC",
    year: "numeric",
    month: "short",
    day: "numeric",
  });
}

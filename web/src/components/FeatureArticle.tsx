import Link from "next/link";
import type { ReactNode } from "react";
import JsonLd from "@/components/JsonLd";
import { featurePath, type FeaturePage } from "@/lib/featurePages";
import { modOrigin } from "@/lib/site";

interface FeatureArticleProps {
  page: FeaturePage;
  heading: string;
  related: FeaturePage[];
  children: ReactNode;
}

export default function FeatureArticle({ page, heading, related, children }: FeatureArticleProps) {
  const trail = [
    { name: "Home", path: "/" },
    { name: "Features", path: "/features" },
    { name: page.name, path: featurePath(page) },
  ];

  return (
    <article className="prose">
      <JsonLd
        data={{
          "@context": "https://schema.org",
          "@type": "BreadcrumbList",
          itemListElement: trail.map(({ name, path }, index) => ({
            "@type": "ListItem",
            position: index + 1,
            name,
            item: modOrigin + path,
          })),
        }}
      />
      <nav className="breadcrumbs" aria-label="Breadcrumb">
        <Link href="/">Home</Link> / <Link href="/features">Features</Link> / <span aria-current="page">{page.name}</span>
      </nav>
      <h1>{heading}</h1>
      {children}
      <h2>More features</h2>
      <ul>
        {related.map((other) => (
          <li key={other.slug}><Link href={featurePath(other)}>{other.name}</Link>: {other.summary}</li>
        ))}
        <li><Link href="/features">All features</Link></li>
      </ul>
      <p><Link href="/">Download for Minecraft 26.2 or 26.3</Link></p>
    </article>
  );
}

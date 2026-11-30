import Link from "next/link";
import type { ReactNode } from "react";

type SiteLink = {
  label: string;
  href: string;
  internal?: boolean;
};

type SiteShellProps = {
  brand: string;
  brandHref: string;
  nav: SiteLink[];
  disclaimer: string;
  footerLinks: SiteLink[];
  children: ReactNode;
};

function renderLink({ label, href, internal }: SiteLink) {
  const Anchor = internal ? Link : "a";
  return <Anchor key={href} href={href}>{label}</Anchor>;
}

export default function SiteShell({ brand, brandHref, nav, disclaimer, footerLinks, children }: SiteShellProps) {
  return (
    <div className="site">
      <header className="site-header">
        <a href={brandHref} className="brand">{brand}</a>
        <nav className="quiet-links" aria-label="Main navigation">
          {nav.map(renderLink)}
        </nav>
      </header>
      <main>{children}</main>
      <footer className="site-footer">
        <span>{disclaimer}</span>
        <div className="quiet-links">
          {footerLinks.map(renderLink)}
        </div>
      </footer>
    </div>
  );
}

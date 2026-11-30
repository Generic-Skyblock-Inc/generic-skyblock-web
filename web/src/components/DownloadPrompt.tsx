"use client";

import Link from "next/link";
import { useId, useRef } from "react";

interface DownloadPromptProps {
  tag?: string;
  options: { version: string; href: string; subtitle: string }[];
  releasesUrl: string;
}

export default function DownloadPrompt({ tag, options, releasesUrl }: DownloadPromptProps) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  return (
    <>
      <button
        className="button button-primary"
        type="button"
        aria-haspopup="dialog"
        onClick={() => dialog.current?.showModal()}
      >
        Download
      </button>
      <dialog
        ref={dialog}
        className="download-dialog"
        aria-labelledby={titleId}
        onClick={(event) => {
          if (event.target === event.currentTarget) event.currentTarget.close();
        }}
      >
        <div className="download-content">
          <div className="download-header">
            <div>
              <h2 id={titleId}>Choose Minecraft version</h2>
              {tag && <code>{tag}</code>}
            </div>
            <form method="dialog">
              <button className="button" type="submit">Close</button>
            </form>
          </div>
          <ul className="download-options">
            {options.map(({ version, href, subtitle }) => (
              <li key={version}>
                <a className="button download-option" href={href}>
                  <strong>Minecraft {version}</strong>
                  <span>{subtitle}</span>
                </a>
              </li>
            ))}
          </ul>
          <div className="download-footer quiet-links">
            <Link href="/releases">All releases</Link>
            <a href={releasesUrl}>GitHub Releases ↗</a>
          </div>
        </div>
      </dialog>
    </>
  );
}

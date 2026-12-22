import { Fragment, type ReactNode } from "react";

type Block =
  | { kind: "heading"; text: string }
  | { kind: "list"; items: string[] }
  | { kind: "paragraph"; text: string };

const inlinePattern = /`([^`]+)`|\*\*([^*]+)\*\*|\[([^\]]+)\]\((https:\/\/[^\s)]+)\)/g;

function parseBlocks(notes: string): Block[] {
  const blocks: Block[] = [];
  let open: Block | undefined;
  for (const line of notes.split(/\r?\n/)) {
    const text = line.trim();
    if (/^(?:[-*]\s+)?bump version to \S+$/i.test(text)) continue;
    const heading = /^#{1,6}\s+(.+)$/.exec(text);
    const item = /^[-*]\s+(.+)$/.exec(text);
    if (!text) {
      if (open?.kind === "paragraph") open = undefined;
    } else if (heading) {
      blocks.push({ kind: "heading", text: heading[1] });
      open = undefined;
    } else if (item && open?.kind === "list") {
      open.items.push(item[1]);
    } else if (item) {
      open = { kind: "list", items: [item[1]] };
      blocks.push(open);
    } else if (open?.kind === "list") {
      open.items[open.items.length - 1] += ` ${text}`;
    } else if (open?.kind === "paragraph") {
      open.text += ` ${text}`;
    } else {
      open = { kind: "paragraph", text };
      blocks.push(open);
    }
  }
  return blocks;
}

function renderInline(text: string): ReactNode[] {
  const parts: ReactNode[] = [];
  let end = 0;
  for (const match of text.matchAll(inlinePattern)) {
    const [whole, code, bold, label, href] = match;
    parts.push(text.slice(end, match.index));
    if (code) parts.push(<code key={match.index}>{code}</code>);
    else if (bold) parts.push(<strong key={match.index}>{bold}</strong>);
    else parts.push(<a key={match.index} href={href}>{label}</a>);
    end = match.index + whole.length;
  }
  parts.push(text.slice(end));
  return parts;
}

export function ReleaseNotes({ notes }: { notes: string }) {
  const blocks = parseBlocks(notes);
  if (blocks.length === 0) return null;
  return (
    <div className="release-notes">
      {blocks.map((block, index) => (
        <Fragment key={index}>
          {block.kind === "heading" && <h3>{renderInline(block.text)}</h3>}
          {block.kind === "paragraph" && <p>{renderInline(block.text)}</p>}
          {block.kind === "list" && (
            <ul>{block.items.map((item, itemIndex) => <li key={itemIndex}>{renderInline(item)}</li>)}</ul>
          )}
        </Fragment>
      ))}
    </div>
  );
}

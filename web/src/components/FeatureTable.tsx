import type { ModFeature } from "@/lib/featureCatalog";

export default function FeatureTable({ rows }: { rows: ModFeature[] }) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr><th scope="col">Feature</th><th scope="col">What it does</th><th scope="col">Default</th></tr>
        </thead>
        <tbody>
          {rows.map(({ name, text, on }) => (
            <tr key={name}><th scope="row">{name}</th><td>{text}</td><td>{on ? "On" : "Off"}</td></tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

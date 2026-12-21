export default function CommandTable({ label = "Command", rows }: { label?: string; rows: [command: string, result: string][] }) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr><th scope="col">{label}</th><th scope="col">What it does</th></tr>
        </thead>
        <tbody>
          {rows.map(([command, result]) => (
            <tr key={command}><td><code>{command}</code></td><td>{result}</td></tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

import type { components } from "../../shared/api/schema";
import { formatDateTime } from "../../shared/lib/format";
import { orderStatusLabel } from "./statusLabels";

type StatusChange = components["schemas"]["StatusChange"];

export function StatusHistory({ changes }: { changes: StatusChange[] }) {
  return (
    <section className="status-history" aria-labelledby="status-history-heading">
      <h2 id="status-history-heading">Order status history</h2>
      <ol>
        {changes.map((change) => (
          <li key={`${change.status}-${change.changedAt}`}>
            <strong>{orderStatusLabel(change.status)}</strong>
            {" — "}
            <time dateTime={change.changedAt}>
              {formatDateTime(change.changedAt) ?? "Date unavailable"}
            </time>
          </li>
        ))}
      </ol>
    </section>
  );
}

import type { OrderStatus } from '../types';
import { humanize } from '../utils/format';

export function StatusBadge({ status }: { status: OrderStatus }) {
  return (
    <span className={`badge badge-${status.toLowerCase()}`} data-testid="status-badge">
      {humanize(status)}
    </span>
  );
}

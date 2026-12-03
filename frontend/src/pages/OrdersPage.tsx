import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks';
import { ORDER_STATUSES, type OrderStatus } from '../types';
import { humanize } from '../utils/format';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { OrdersTable } from '../components/OrdersTable';

function parseStatus(v: string | null): OrderStatus | '' {
  return v && (ORDER_STATUSES as readonly string[]).includes(v) ? (v as OrderStatus) : '';
}

export function OrdersPage() {
  const [params, setParams] = useSearchParams();
  const status = parseStatus(params.get('status'));
  const { data: orders, error, loading, reload } = useAsync(() => api.listOrders({ status }), [status]);

  const setStatus = (s: OrderStatus | '') => {
    const next = new URLSearchParams(params);
    if (s) next.set('status', s);
    else next.delete('status');
    setParams(next, { replace: true });
  };

  return (
    <>
      <PageHeader
        title="Orders"
        subtitle="Newest first"
        actions={
          <Link to="/orders/new" className="btn btn-primary">
            New order
          </Link>
        }
      />

      <div className="toolbar">
        <div className="chips" role="group" aria-label="Filter by status">
          {(['', ...ORDER_STATUSES] as const).map((s) => (
            <button
              key={s || 'ALL'}
              type="button"
              className={`chip${status === s ? ' active' : ''}`}
              aria-pressed={status === s}
              onClick={() => setStatus(s)}
            >
              {s ? humanize(s) : 'All'}
            </button>
          ))}
        </div>
        <label className="sr-only" htmlFor="status-filter">
          Status
        </label>
        <select
          id="status-filter"
          className="input select-compact"
          value={status}
          onChange={(e) => setStatus(e.target.value as OrderStatus | '')}
        >
          <option value="">All statuses</option>
          {ORDER_STATUSES.map((s) => (
            <option key={s} value={s}>
              {humanize(s)}
            </option>
          ))}
        </select>
      </div>

      <ErrorAlert error={error} title="Could not load orders." onRetry={reload} />
      <section className="card">
        {loading && !orders ? (
          <Loading />
        ) : orders && orders.length > 0 ? (
          <OrdersTable orders={orders} />
        ) : (
          !error && <EmptyState title={status ? `No ${humanize(status).toLowerCase()} orders` : 'No orders yet'} />
        )}
      </section>
    </>
  );
}

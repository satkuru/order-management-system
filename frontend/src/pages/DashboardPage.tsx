import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks';
import { ORDER_STATUSES, type OrderStatus } from '../types';
import { formatCurrency, humanize } from '../utils/format';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { OrdersTable } from '../components/OrdersTable';

const RECENT_LIMIT = 5;

export function DashboardPage() {
  const { data: orders, error, loading, reload } = useAsync(() => api.listOrders(), []);

  const counts = ORDER_STATUSES.reduce(
    (acc, s) => ({ ...acc, [s]: 0 }),
    {} as Record<OrderStatus, number>,
  );
  let revenue = 0;
  for (const o of orders ?? []) {
    counts[o.status] = (counts[o.status] ?? 0) + 1;
    if (o.status !== 'CANCELLED') revenue += Number(o.totalAmount) || 0;
  }

  return (
    <>
      <PageHeader
        title="Dashboard"
        subtitle="Overview of orders across all customers"
        actions={
          <Link to="/orders/new" className="btn btn-primary">
            New order
          </Link>
        }
      />
      <ErrorAlert error={error} title="Could not load orders." onRetry={reload} />
      {loading && !orders ? (
        <Loading />
      ) : (
        orders && (
          <>
            <section className="stats" aria-label="Orders by status">
              <div className="stat stat-total">
                <span className="stat-label">Total orders</span>
                <span className="stat-value" data-testid="count-TOTAL">
                  {orders.length}
                </span>
                <span className="stat-sub">{formatCurrency(revenue)} non-cancelled</span>
              </div>
              {ORDER_STATUSES.map((s) => (
                <Link key={s} to={`/orders?status=${s}`} className={`stat stat-${s.toLowerCase()}`}>
                  <span className="stat-label">{humanize(s)}</span>
                  <span className="stat-value" data-testid={`count-${s}`}>
                    {counts[s]}
                  </span>
                </Link>
              ))}
            </section>

            <section className="card">
              <div className="card-header">
                <h2>Recent orders</h2>
                <Link to="/orders" className="link">
                  View all
                </Link>
              </div>
              {orders.length === 0 ? (
                <EmptyState title="No orders yet">
                  <Link to="/orders/new" className="btn btn-primary">
                    Create the first order
                  </Link>
                </EmptyState>
              ) : (
                <OrdersTable orders={orders.slice(0, RECENT_LIMIT)} />
              )}
            </section>
          </>
        )
      )}
    </>
  );
}

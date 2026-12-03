import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks';
import type { OrderStatus } from '../types';
import { formatCurrency, formatDateTime, humanize, shortId } from '../utils/format';
import { STATUS_ACTION_LABEL, nextStatuses } from '../utils/orderStatus';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { StatusBadge } from '../components/StatusBadge';

export function OrderDetailPage() {
  const { id = '' } = useParams();
  const order = useAsync(() => api.getOrder(id), [id]);
  const events = useAsync(() => api.getOrderEvents(id), [id]);
  const [busy, setBusy] = useState<OrderStatus | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const changeStatus = async (target: OrderStatus) => {
    setBusy(target);
    setActionError(null);
    try {
      if (target === 'CANCELLED') {
        await api.cancelOrder(id);
        order.reload();
      } else {
        order.setData(await api.updateOrderStatus(id, target));
      }
      events.reload();
    } catch (e) {
      setActionError(e);
    } finally {
      setBusy(null);
    }
  };

  if (order.loading && !order.data) return <Loading label="Loading order…" />;

  if (!order.data) {
    const notFound = (order.error as { status?: number } | undefined)?.status === 404;
    return notFound ? (
      <EmptyState title="Order not found">
        <Link to="/orders" className="btn">
          Back to orders
        </Link>
      </EmptyState>
    ) : (
      <ErrorAlert error={order.error} title="Could not load order." onRetry={order.reload} />
    );
  }

  const o = order.data;
  const actions = nextStatuses(o.status);
  const sortedEvents = [...(events.data ?? [])].sort(
    (a, b) => new Date(a.occurredAt).getTime() - new Date(b.occurredAt).getTime(),
  );

  return (
    <>
      <nav className="breadcrumb" aria-label="Breadcrumb">
        <Link to="/orders">Orders</Link> <span aria-hidden="true">/</span> <span className="mono">#{shortId(o.id)}</span>
      </nav>
      <PageHeader
        title={`Order #${shortId(o.id)}`}
        subtitle={
          <>
            {o.customerName ?? o.customerId} · created {formatDateTime(o.createdAt)}
          </>
        }
        actions={<StatusBadge status={o.status} />}
      />

      <ErrorAlert error={actionError} title="Status change failed." />

      <div className="grid-2">
        <section className="card">
          <div className="card-header">
            <h2>Items</h2>
          </div>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th className="num">Qty</th>
                  <th className="num">Unit price</th>
                  <th className="num">Line total</th>
                </tr>
              </thead>
              <tbody>
                {o.items.map((it) => (
                  <tr key={it.id ?? it.productId}>
                    <td data-label="Product">{it.productName}</td>
                    <td data-label="Qty" className="num">
                      {it.quantity}
                    </td>
                    <td data-label="Unit price" className="num">
                      {formatCurrency(it.unitPrice)}
                    </td>
                    <td data-label="Line total" className="num">
                      {formatCurrency(it.lineTotal)}
                    </td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr>
                  <th colSpan={3} className="num">
                    Total
                  </th>
                  <th className="num" data-testid="order-total">
                    {formatCurrency(o.totalAmount)}
                  </th>
                </tr>
              </tfoot>
            </table>
          </div>
        </section>

        <div className="stack">
          <section className="card">
            <div className="card-header">
              <h2>Actions</h2>
            </div>
            {actions.length === 0 ? (
              <p className="muted">
                This order is {humanize(o.status).toLowerCase()}; no further status changes are possible.
              </p>
            ) : (
              <div className="actions">
                {actions.map((s) => (
                  <button
                    key={s}
                    type="button"
                    className={`btn ${s === 'CANCELLED' ? 'btn-danger' : 'btn-primary'}`}
                    disabled={busy !== null}
                    onClick={() => changeStatus(s)}
                  >
                    {busy === s ? 'Working…' : STATUS_ACTION_LABEL[s]}
                  </button>
                ))}
              </div>
            )}
            <dl className="meta">
              <dt>Last updated</dt>
              <dd>{formatDateTime(o.updatedAt)}</dd>
              <dt>Order ID</dt>
              <dd className="mono small">{o.id}</dd>
            </dl>
          </section>

          <section className="card">
            <div className="card-header">
              <h2>Event history</h2>
              <button type="button" className="btn btn-sm btn-ghost" onClick={events.reload} disabled={events.loading}>
                Refresh
              </button>
            </div>
            <ErrorAlert error={events.error} title="Could not load events." />
            {events.loading && !events.data ? (
              <Loading label="Loading events…" />
            ) : sortedEvents.length === 0 ? (
              <p className="muted">
                No events recorded yet. Events arrive asynchronously via Kafka — try refreshing in a moment.
              </p>
            ) : (
              <ol className="timeline" aria-label="Event history">
                {sortedEvents.map((ev) => (
                  <li key={ev.eventId} className="timeline-item">
                    <span className={`timeline-dot dot-${ev.status.toLowerCase()}`} aria-hidden="true" />
                    <div>
                      <div className="timeline-title">
                        {humanize(ev.eventType)} {ev.status && <StatusBadge status={ev.status} />}
                      </div>
                      <div className="muted small">{formatDateTime(ev.occurredAt)}</div>
                    </div>
                  </li>
                ))}
              </ol>
            )}
          </section>
        </div>
      </div>
    </>
  );
}

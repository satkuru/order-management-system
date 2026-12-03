import { Link } from 'react-router-dom';
import type { Order } from '../types';
import { formatCurrency, formatDateTime, shortId } from '../utils/format';
import { StatusBadge } from './StatusBadge';

export function OrdersTable({ orders }: { orders: Order[] }) {
  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr>
            <th>Order</th>
            <th>Customer</th>
            <th>Status</th>
            <th className="num">Items</th>
            <th className="num">Total</th>
            <th>Created</th>
          </tr>
        </thead>
        <tbody>
          {orders.map((o) => (
            <tr key={o.id}>
              <td data-label="Order">
                <Link to={`/orders/${o.id}`} className="mono">
                  #{shortId(o.id)}
                </Link>
              </td>
              <td data-label="Customer">{o.customerName ?? shortId(o.customerId)}</td>
              <td data-label="Status">
                <StatusBadge status={o.status} />
              </td>
              <td data-label="Items" className="num">
                {o.items?.reduce((n, i) => n + i.quantity, 0) ?? 0}
              </td>
              <td data-label="Total" className="num">
                {formatCurrency(o.totalAmount)}
              </td>
              <td data-label="Created">{formatDateTime(o.createdAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

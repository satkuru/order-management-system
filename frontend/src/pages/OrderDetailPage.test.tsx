import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Order, OrderEvent } from '../types';
import { ORDER_ID, callsTo, json, makeEvent, makeOrder, mockFetch, noContent, problem, renderAt } from '../test/utils';

const path = `/api/orders/${ORDER_ID}`;

function statefulBackend(initial: Order, events: OrderEvent[] = [makeEvent()]) {
  let order = initial;
  const evts = [...events];
  const spy = mockFetch({
    [`GET ${path}`]: () => json(order),
    [`GET ${path}/events`]: () => json(evts),
    [`PATCH ${path}/status`]: (_url: URL, init: RequestInit) => {
      const { status } = JSON.parse(init.body as string);
      order = { ...order, status };
      evts.push(makeEvent({ eventId: `e${evts.length + 1}`, eventType: 'ORDER_STATUS_CHANGED', status, occurredAt: '2026-12-03T11:00:00Z' }));
      return json(order);
    },
    [`DELETE ${path}`]: () => {
      order = { ...order, status: 'CANCELLED' };
      evts.push(makeEvent({ eventId: `e${evts.length + 1}`, eventType: 'ORDER_CANCELLED', status: 'CANCELLED', occurredAt: '2026-12-03T12:00:00Z' }));
      return noContent();
    },
  });
  return spy;
}

function actionButtons() {
  return screen
    .getByRole('heading', { name: 'Actions' })
    .closest('section')!
    .querySelectorAll('button');
}

describe('OrderDetailPage', () => {
  it('renders items, total, status and events', async () => {
    statefulBackend(makeOrder());
    renderAt(`/orders/${ORDER_ID}`);

    expect(await screen.findByRole('heading', { name: 'Order #0b6f1c2e' })).toBeInTheDocument();
    expect(screen.getByText('Ada Lovelace', { exact: false })).toBeInTheDocument();
    expect(screen.getByText('Wireless Mouse')).toBeInTheDocument();
    expect(screen.getByText('Mechanical Keyboard')).toBeInTheDocument();
    expect(screen.getByText('$59.98')).toBeInTheDocument();
    expect(screen.getByTestId('order-total')).toHaveTextContent('$149.48');
    expect(screen.getAllByTestId('status-badge')[0]).toHaveTextContent('Created');

    const history = await screen.findByRole('list', { name: 'Event history' });
    expect(within(history).getAllByRole('listitem')).toHaveLength(1);
    expect(history).toHaveTextContent('Order created');
  });

  it.each([
    ['CREATED', ['Confirm', 'Cancel order']],
    ['CONFIRMED', ['Mark shipped', 'Cancel order']],
    ['SHIPPED', ['Mark delivered']],
    ['DELIVERED', []],
    ['CANCELLED', []],
  ] as const)('in status %s shows only allowed actions %j', async (status, labels) => {
    statefulBackend(makeOrder({ status }));
    renderAt(`/orders/${ORDER_ID}`);
    await screen.findByRole('heading', { name: 'Actions' });

    expect([...actionButtons()].map((b) => b.textContent)).toEqual(labels);
    if (labels.length === 0) {
      expect(screen.getByText(/no further status changes are possible/)).toBeInTheDocument();
    }
  });

  it('sends PATCH on Confirm, updates the badge and reloads events', async () => {
    const spy = statefulBackend(makeOrder());
    const user = userEvent.setup();
    renderAt(`/orders/${ORDER_ID}`);

    await user.click(await screen.findByRole('button', { name: 'Confirm' }));

    await screen.findByRole('button', { name: 'Mark shipped' });
    const patches = callsTo(spy, 'PATCH', `${path}/status`);
    expect(patches).toHaveLength(1);
    expect(JSON.parse(patches[0][1]!.body as string)).toEqual({ status: 'CONFIRMED' });
    expect(screen.getAllByTestId('status-badge')[0]).toHaveTextContent('Confirmed');
    await waitFor(() =>
      expect(within(screen.getByRole('list', { name: 'Event history' })).getAllByRole('listitem')).toHaveLength(2),
    );
    expect(callsTo(spy, 'DELETE', path)).toHaveLength(0);
  });

  it('sends DELETE on Cancel order and shows the cancelled state', async () => {
    const spy = statefulBackend(makeOrder({ status: 'CONFIRMED' }));
    const user = userEvent.setup();
    renderAt(`/orders/${ORDER_ID}`);

    await user.click(await screen.findByRole('button', { name: 'Cancel order' }));

    expect(await screen.findByText(/no further status changes are possible/)).toBeInTheDocument();
    expect(callsTo(spy, 'DELETE', path)).toHaveLength(1);
    expect(callsTo(spy, 'PATCH', `${path}/status`)).toHaveLength(0);
    expect(screen.getAllByTestId('status-badge')[0]).toHaveTextContent('Cancelled');
    await waitFor(() => expect(screen.getByRole('list', { name: 'Event history' })).toHaveTextContent('Order cancelled'));
  });

  it('shows a 409 from the server as an alert', async () => {
    mockFetch({
      [`GET ${path}`]: makeOrder({ status: 'CONFIRMED' }),
      [`GET ${path}/events`]: [],
      [`PATCH ${path}/status`]: problem(409, 'Cannot change order status from CONFIRMED to SHIPPED'),
    });
    const user = userEvent.setup();
    renderAt(`/orders/${ORDER_ID}`);

    await user.click(await screen.findByRole('button', { name: 'Mark shipped' }));
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Status change failed.');
    expect(alert).toHaveTextContent('Cannot change order status');
    expect(screen.getByText(/No events recorded yet/)).toBeInTheDocument();
  });

  it('shows "Order not found" for 404', async () => {
    mockFetch({
      [`GET ${path}`]: problem(404, 'Order not found', undefined, 'Resource not found'),
      [`GET ${path}/events`]: problem(404, 'Order not found', undefined, 'Resource not found'),
    });
    renderAt(`/orders/${ORDER_ID}`);
    expect(await screen.findByText('Order not found')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to orders' })).toBeInTheDocument();
  });
});

import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Order } from '../types';
import { json, makeOrder, mockFetch, renderAt } from '../test/utils';

const all: Order[] = [
  makeOrder({ id: 'aaaa1111-0000-0000-0000-000000000001', status: 'CREATED' }),
  makeOrder({ id: 'bbbb2222-0000-0000-0000-000000000002', status: 'SHIPPED' }),
];

function backend() {
  return mockFetch({
    'GET /api/orders': (url: URL) => {
      const status = url.searchParams.get('status');
      return json(status ? all.filter((o) => o.status === status) : all);
    },
  });
}

function requestedUrls(spy: ReturnType<typeof backend>) {
  return spy.mock.calls.map(([u]) => String(u));
}

describe('OrdersPage', () => {
  it('lists all orders, then filters by status chip', async () => {
    const spy = backend();
    const user = userEvent.setup();
    renderAt('/orders');

    expect(await screen.findByRole('link', { name: '#aaaa1111' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '#bbbb2222' })).toBeInTheDocument();
    expect(requestedUrls(spy)).toContain('/api/orders');

    await user.click(screen.getByRole('button', { name: 'Shipped' }));

    await waitFor(() => expect(screen.queryByRole('link', { name: '#aaaa1111' })).not.toBeInTheDocument());
    expect(screen.getByRole('link', { name: '#bbbb2222' })).toBeInTheDocument();
    expect(requestedUrls(spy)).toContain('/api/orders?status=SHIPPED');
    expect(screen.getByRole('button', { name: 'Shipped' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('reads the status filter from the URL and supports the select', async () => {
    const spy = backend();
    const user = userEvent.setup();
    renderAt('/orders?status=DELIVERED');

    expect(await screen.findByText('No delivered orders')).toBeInTheDocument();
    expect(requestedUrls(spy)).toContain('/api/orders?status=DELIVERED');

    await user.selectOptions(screen.getByLabelText('Status'), '');
    expect(await screen.findByRole('link', { name: '#aaaa1111' })).toBeInTheDocument();
  });

  it('ignores an unknown status in the URL', async () => {
    const spy = backend();
    renderAt('/orders?status=BOGUS');
    await screen.findByRole('link', { name: '#aaaa1111' });
    expect(requestedUrls(spy)).toEqual(['/api/orders']);
  });

  it('shows an error alert with retry when loading fails', async () => {
    mockFetch({});
    renderAt('/orders');
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Could not load orders.');
    expect(screen.getByRole('button', { name: 'Retry' })).toBeInTheDocument();
  });
});

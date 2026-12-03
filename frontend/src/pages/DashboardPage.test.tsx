import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { makeOrder, mockFetch, renderAt } from '../test/utils';

describe('DashboardPage', () => {
  it('shows counts per status and non-cancelled revenue', async () => {
    mockFetch({
      'GET /api/orders': [
        makeOrder({ id: 'o1-aaaaaaaa', status: 'CREATED', totalAmount: 10 }),
        makeOrder({ id: 'o2-aaaaaaaa', status: 'CREATED', totalAmount: 20 }),
        makeOrder({ id: 'o3-aaaaaaaa', status: 'SHIPPED', totalAmount: 30 }),
        makeOrder({ id: 'o4-aaaaaaaa', status: 'CANCELLED', totalAmount: 1000 }),
      ],
    });
    renderAt('/');

    expect(await screen.findByTestId('count-TOTAL')).toHaveTextContent('4');
    expect(screen.getByTestId('count-CREATED')).toHaveTextContent('2');
    expect(screen.getByTestId('count-CONFIRMED')).toHaveTextContent('0');
    expect(screen.getByTestId('count-SHIPPED')).toHaveTextContent('1');
    expect(screen.getByTestId('count-DELIVERED')).toHaveTextContent('0');
    expect(screen.getByTestId('count-CANCELLED')).toHaveTextContent('1');
    expect(screen.getByText('$60.00 non-cancelled')).toBeInTheDocument();
    expect(screen.getByTestId('count-SHIPPED').closest('a')).toHaveAttribute('href', '/orders?status=SHIPPED');
  });

  it('shows an empty state with no orders', async () => {
    mockFetch({ 'GET /api/orders': [] });
    renderAt('/');
    expect(await screen.findByText('No orders yet')).toBeInTheDocument();
    expect(screen.getByTestId('count-TOTAL')).toHaveTextContent('0');
  });
});

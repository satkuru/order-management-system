import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import {
  ORDER_ID,
  callsTo,
  customers,
  makeEvent,
  makeOrder,
  mockFetch,
  problem,
  products,
  renderAt,
} from '../test/utils';

const baseRoutes = {
  'GET /api/customers': customers,
  'GET /api/products': products,
};

async function ready() {
  return screen.findByRole('button', { name: 'Place order' });
}

describe('NewOrderPage', () => {
  it('adds lines and shows a live total', async () => {
    mockFetch(baseRoutes);
    const user = userEvent.setup();
    renderAt('/orders/new');
    await ready();

    expect(screen.getAllByTestId('order-line')).toHaveLength(1);
    expect(screen.getByTestId('order-total')).toHaveTextContent('$0.00');

    await user.selectOptions(screen.getByLabelText('Product 1'), 'p1');
    expect(screen.getByTestId('order-total')).toHaveTextContent('$29.99');

    const qty1 = within(screen.getAllByTestId('order-line')[0]).getByLabelText('Quantity');
    await user.clear(qty1);
    await user.type(qty1, '3');
    expect(screen.getByTestId('order-total')).toHaveTextContent('$89.97');

    await user.click(screen.getByRole('button', { name: '+ Add product' }));
    expect(screen.getAllByTestId('order-line')).toHaveLength(2);
    await user.selectOptions(screen.getByLabelText('Product 2'), 'p2');
    expect(screen.getByTestId('order-total')).toHaveTextContent('$179.47');
    expect(screen.getByLabelText('Line 2 total')).toHaveTextContent('$89.50');

    // remove the first line
    await user.click(screen.getByRole('button', { name: 'Remove line 1' }));
    expect(screen.getAllByTestId('order-line')).toHaveLength(1);
    expect(screen.getByTestId('order-total')).toHaveTextContent('$89.50');
  });

  it('disables out-of-stock products and warns when quantity exceeds stock', async () => {
    mockFetch(baseRoutes);
    const user = userEvent.setup();
    renderAt('/orders/new');
    await ready();

    expect(screen.getByRole('option', { name: /Sold Out Thing/ })).toBeDisabled();
    await user.selectOptions(screen.getByLabelText('Product 1'), 'p2');
    const qty = screen.getByLabelText('Quantity');
    await user.clear(qty);
    await user.type(qty, '4');
    expect(screen.getByText(/Only 3 in stock/)).toBeInTheDocument();
  });

  it('validates on the client before submitting', async () => {
    const spy = mockFetch(baseRoutes);
    const user = userEvent.setup();
    renderAt('/orders/new');
    await ready();

    await user.click(screen.getByRole('button', { name: 'Place order' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Please choose a customer.');

    await user.selectOptions(screen.getByLabelText('Customer'), 'c1');
    await user.click(screen.getByRole('button', { name: 'Place order' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Add at least one product.');

    await user.selectOptions(screen.getByLabelText('Product 1'), 'p1');
    await user.click(screen.getByRole('button', { name: '+ Add product' }));
    await user.selectOptions(screen.getByLabelText('Product 2'), 'p1');
    await user.click(screen.getByRole('button', { name: 'Place order' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Each product may only appear once');

    const qty2 = within(screen.getAllByTestId('order-line')[1]).getByLabelText('Quantity');
    await user.selectOptions(screen.getByLabelText('Product 2'), 'p2');
    await user.clear(qty2);
    await user.click(screen.getByRole('button', { name: 'Place order' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Quantities must be whole numbers');

    expect(callsTo(spy, 'POST', '/api/orders')).toHaveLength(0);
  });

  it('submits the payload and navigates to the new order', async () => {
    const spy = mockFetch({
      ...baseRoutes,
      'POST /api/orders': () => new Response(JSON.stringify(makeOrder()), { status: 201, headers: { 'Content-Type': 'application/json' } }),
      [`GET /api/orders/${ORDER_ID}`]: makeOrder(),
      [`GET /api/orders/${ORDER_ID}/events`]: [makeEvent()],
    });
    const user = userEvent.setup();
    renderAt('/orders/new');
    await ready();

    await user.selectOptions(screen.getByLabelText('Customer'), 'c1');
    await user.selectOptions(screen.getByLabelText('Product 1'), 'p1');
    const qty = screen.getByLabelText('Quantity');
    await user.clear(qty);
    await user.type(qty, '2');
    await user.click(screen.getByRole('button', { name: '+ Add product' }));
    await user.selectOptions(screen.getByLabelText('Product 2'), 'p2');
    // an empty extra line is ignored
    await user.click(screen.getByRole('button', { name: '+ Add product' }));
    await user.click(screen.getByRole('button', { name: 'Place order' }));

    expect(await screen.findByRole('heading', { name: /Order #0b6f1c2e/ })).toBeInTheDocument();
    const posts = callsTo(spy, 'POST', '/api/orders');
    expect(posts).toHaveLength(1);
    expect(JSON.parse(posts[0][1]!.body as string)).toEqual({
      customerId: 'c1',
      items: [
        { productId: 'p1', quantity: 2 },
        { productId: 'p2', quantity: 1 },
      ],
    });
  });

  it('shows the server 409 (insufficient stock) as an alert and stays on the form', async () => {
    mockFetch({
      ...baseRoutes,
      'POST /api/orders': problem(409, 'Insufficient stock for product KEYB-001: requested 4, available 3'),
    });
    const user = userEvent.setup();
    renderAt('/orders/new');
    await ready();

    await user.selectOptions(screen.getByLabelText('Customer'), 'c1');
    await user.selectOptions(screen.getByLabelText('Product 1'), 'p2');
    const qty = screen.getByLabelText('Quantity');
    await user.clear(qty);
    await user.type(qty, '4');
    await user.click(screen.getByRole('button', { name: 'Place order' }));

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Order could not be created.');
    expect(alert).toHaveTextContent('Insufficient stock for product KEYB-001');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Place order' })).toBeEnabled());
  });

  it('explains when there are no customers or products', async () => {
    mockFetch({ 'GET /api/customers': [], 'GET /api/products': products });
    renderAt('/orders/new');
    expect(await screen.findByText(/need at least one customer and one product/)).toBeInTheDocument();
  });
});

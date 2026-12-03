import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Product } from '../types';
import { callsTo, json, mockFetch, problem, products, renderAt } from '../test/utils';

async function openForm() {
  const user = userEvent.setup();
  renderAt('/products');
  await screen.findByText('MOUSE-001');
  await user.click(screen.getByRole('button', { name: 'New product' }));
  return user;
}

describe('ProductsPage', () => {
  it('lists products', async () => {
    mockFetch({ 'GET /api/products': products });
    renderAt('/products');
    expect(await screen.findByText('Wireless Mouse')).toBeInTheDocument();
    expect(screen.getByText('$29.99')).toBeInTheDocument();
  });

  it('validates on the client', async () => {
    const spy = mockFetch({ 'GET /api/products': products });
    const user = await openForm();

    await user.clear(screen.getByLabelText('Stock quantity'));
    await user.click(screen.getByRole('button', { name: 'Create product' }));

    expect(screen.getByText('SKU is required')).toBeInTheDocument();
    expect(screen.getByText('Name is required')).toBeInTheDocument();
    expect(screen.getByText('Price must be a number ≥ 0')).toBeInTheDocument();
    expect(screen.getByText('Stock must be a whole number ≥ 0')).toBeInTheDocument();
    expect(callsTo(spy, 'POST', '/api/products')).toHaveLength(0);
  });

  it('creates a product and refreshes the list', async () => {
    let list: Product[] = [...products];
    const spy = mockFetch({
      'GET /api/products': () => json(list),
      'POST /api/products': (_u: URL, init: RequestInit) => {
        const body = JSON.parse(init.body as string);
        const created = { ...body, id: 'p9', createdAt: '2026-12-03T10:00:00Z' };
        list = [...list, created];
        return json(created, 201);
      },
    });
    const user = await openForm();

    await user.type(screen.getByLabelText('SKU'), ' LAMP-001 ');
    await user.type(screen.getByLabelText('Name'), 'Desk Lamp');
    await user.type(screen.getByLabelText('Price'), '24.5');
    await user.clear(screen.getByLabelText('Stock quantity'));
    await user.type(screen.getByLabelText('Stock quantity'), '12');
    await user.click(screen.getByRole('button', { name: 'Create product' }));

    expect(await screen.findByText('LAMP-001')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'New product' })).not.toBeInTheDocument();
    const posts = callsTo(spy, 'POST', '/api/products');
    expect(JSON.parse(posts[0][1]!.body as string)).toEqual({ sku: 'LAMP-001', name: 'Desk Lamp', price: 24.5, stockQuantity: 12 });
  });

  it('maps server field errors onto the form fields', async () => {
    mockFetch({
      'GET /api/products': products,
      'POST /api/products': problem(400, 'Request validation failed', { price: 'numeric value out of bounds', sku: 'size must be between 0 and 64' }, 'Validation failed'),
    });
    const user = await openForm();

    await user.type(screen.getByLabelText('SKU'), 'X'.repeat(10));
    await user.type(screen.getByLabelText('Name'), 'Thing');
    await user.type(screen.getByLabelText('Price'), '1');
    await user.click(screen.getByRole('button', { name: 'Create product' }));

    const priceError = await screen.findByText('numeric value out of bounds', { selector: '.field-error' });
    expect(priceError).toHaveAttribute('id', 'price-error');
    expect(screen.getByText('size must be between 0 and 64', { selector: '.field-error' })).toHaveAttribute('id', 'sku-error');
    expect(screen.getByRole('alert')).toHaveTextContent('Could not save product.');
    expect(screen.getByRole('form', { name: 'New product' })).toBeInTheDocument();
  });

  it('shows duplicate SKU conflict', async () => {
    mockFetch({
      'GET /api/products': products,
      'POST /api/products': problem(409, 'Product with SKU MOUSE-001 already exists'),
    });
    const user = await openForm();
    await user.type(screen.getByLabelText('SKU'), 'MOUSE-001');
    await user.type(screen.getByLabelText('Name'), 'Dup');
    await user.type(screen.getByLabelText('Price'), '1');
    await user.click(screen.getByRole('button', { name: 'Create product' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Product with SKU MOUSE-001 already exists');
  });

  it('edits a product with PUT', async () => {
    const spy = mockFetch({
      'GET /api/products': products,
      'PUT /api/products/p1': (_u: URL, init: RequestInit) => json({ ...products[0], ...JSON.parse(init.body as string) }),
    });
    const user = userEvent.setup();
    renderAt('/products');
    await user.click(await screen.findByRole('button', { name: 'Edit Wireless Mouse' }));
    expect(screen.getByLabelText('SKU')).toHaveValue('MOUSE-001');
    await user.clear(screen.getByLabelText('Stock quantity'));
    await user.type(screen.getByLabelText('Stock quantity'), '7');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));

    await waitFor(() => expect(callsTo(spy, 'PUT', '/api/products/p1')).toHaveLength(1));
    expect(JSON.parse(callsTo(spy, 'PUT', '/api/products/p1')[0][1]!.body as string).stockQuantity).toBe(7);
  });
});

import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Customer } from '../types';
import { callsTo, customers, json, mockFetch, problem, renderAt } from '../test/utils';

describe('CustomersPage', () => {
  it('validates, creates a customer and reloads the list', async () => {
    let list: Customer[] = [...customers];
    const spy = mockFetch({
      'GET /api/customers': () => json(list),
      'POST /api/customers': (_u: URL, init: RequestInit) => {
        const created = { ...JSON.parse(init.body as string), id: 'c9', createdAt: '2026-12-03T10:00:00Z' };
        list = [...list, created];
        return json(created, 201);
      },
    });
    const user = userEvent.setup();
    renderAt('/customers');
    await screen.findByText('ada@example.com');

    await user.click(screen.getByRole('button', { name: 'Add customer' }));
    expect(screen.getByText('Name is required')).toBeInTheDocument();
    expect(screen.getByText('A valid email is required')).toBeInTheDocument();
    expect(callsTo(spy, 'POST', '/api/customers')).toHaveLength(0);

    await user.type(screen.getByLabelText('Name'), 'Grace Hopper');
    await user.type(screen.getByLabelText('Email'), 'grace@example.com');
    await user.click(screen.getByRole('button', { name: 'Add customer' }));

    expect(await screen.findByText('grace@example.com')).toBeInTheDocument();
    expect(screen.getByLabelText('Name')).toHaveValue('');
  });

  it('shows duplicate email conflict', async () => {
    mockFetch({
      'GET /api/customers': customers,
      'POST /api/customers': problem(409, 'Customer with email ada@example.com already exists'),
    });
    const user = userEvent.setup();
    renderAt('/customers');
    await screen.findByText('ada@example.com');
    await user.type(screen.getByLabelText('Name'), 'Ada');
    await user.type(screen.getByLabelText('Email'), 'ada@example.com');
    await user.click(screen.getByRole('button', { name: 'Add customer' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('already exists');
  });
});

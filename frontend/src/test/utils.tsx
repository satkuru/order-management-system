import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { AppRoutes } from '../App';
import type { Customer, Order, OrderEvent, Product } from '../types';

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

export function problem(status: number, detail: string, errors?: Record<string, string>, title = 'Conflict'): Response {
  return new Response(JSON.stringify({ title, status, detail, ...(errors ? { errors } : {}) }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  });
}

export function noContent(): Response {
  return new Response(null, { status: 204 });
}

export type Handler = (url: URL, init: RequestInit) => Response | Promise<Response>;

/**
 * Mocks global fetch. Routes are keyed "METHOD /path" (query string ignored unless the key contains "?").
 * Unmatched requests fail the test loudly with a 500.
 */
export function mockFetch(routes: Record<string, Handler | Response | unknown>) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(String(input instanceof Request ? input.url : input), 'http://localhost');
    const method = (init.method ?? 'GET').toUpperCase();
    const handler =
      routes[`${method} ${url.pathname}${url.search}`] ?? routes[`${method} ${url.pathname}`];
    if (handler === undefined) {
      return new Response(`unmocked ${method} ${url.pathname}${url.search}`, { status: 500 });
    }
    if (typeof handler === 'function') return (handler as Handler)(url, init);
    if (handler instanceof Response) return handler.clone();
    return json(handler);
  });
}

/** Finds the fetch calls made for a method + path. */
export function callsTo(spy: ReturnType<typeof mockFetch>, method: string, path: string) {
  return spy.mock.calls.filter(([input, init]) => {
    const url = new URL(String(input), 'http://localhost');
    return ((init?.method ?? 'GET').toUpperCase() === method && url.pathname === path);
  });
}

export function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  );
}

// ---- fixtures ----
export const customers: Customer[] = [
  { id: 'c1', name: 'Ada Lovelace', email: 'ada@example.com', createdAt: '2026-12-03T10:00:00Z' },
  { id: 'c2', name: 'Alan Turing', email: 'alan@example.com', createdAt: '2026-12-03T10:00:00Z' },
];

export const products: Product[] = [
  { id: 'p1', sku: 'MOUSE-001', name: 'Wireless Mouse', price: 29.99, stockQuantity: 100, createdAt: '2026-12-03T10:00:00Z' },
  { id: 'p2', sku: 'KEYB-001', name: 'Mechanical Keyboard', price: 89.5, stockQuantity: 3, createdAt: '2026-12-03T10:00:00Z' },
  { id: 'p3', sku: 'GONE-001', name: 'Sold Out Thing', price: 5, stockQuantity: 0, createdAt: '2026-12-03T10:00:00Z' },
];

export const ORDER_ID = '0b6f1c2e-1111-4a5b-9c8d-123456789abc';

export function makeOrder(overrides: Partial<Order> = {}): Order {
  return {
    id: ORDER_ID,
    customerId: 'c1',
    customerName: 'Ada Lovelace',
    status: 'CREATED',
    totalAmount: 149.48,
    items: [
      { id: 'i1', productId: 'p1', productName: 'Wireless Mouse', quantity: 2, unitPrice: 29.99, lineTotal: 59.98 },
      { id: 'i2', productId: 'p2', productName: 'Mechanical Keyboard', quantity: 1, unitPrice: 89.5, lineTotal: 89.5 },
    ],
    createdAt: '2026-12-03T10:00:00Z',
    updatedAt: '2026-12-03T10:00:00Z',
    ...overrides,
  };
}

export function makeEvent(overrides: Partial<OrderEvent> = {}): OrderEvent {
  return {
    eventId: 'e1',
    eventType: 'ORDER_CREATED',
    orderId: ORDER_ID,
    customerId: 'c1',
    status: 'CREATED',
    totalAmount: 149.48,
    occurredAt: '2026-12-03T10:00:00Z',
    receivedAt: '2026-12-03T10:00:01Z',
    ...overrides,
  };
}

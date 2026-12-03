import { describe, expect, it, vi } from 'vitest';
import { ApiError, api, errorMessage, isApiError, request } from './client';

function lastCall(spy: ReturnType<typeof vi.spyOn>) {
  const [url, init] = spy.mock.calls[spy.mock.calls.length - 1] as [string, RequestInit];
  return { url, init, headers: new Headers(init.headers) };
}

describe('api client', () => {
  it('returns parsed JSON on success and sends Accept header', async () => {
    const spy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify([{ id: 'p1' }]), { status: 200, headers: { 'Content-Type': 'application/json' } }));

    await expect(api.listProducts()).resolves.toEqual([{ id: 'p1' }]);
    const { url, headers } = lastCall(spy);
    expect(url).toBe('/api/products');
    expect(headers.get('Accept')).toContain('application/json');
    expect(headers.get('Content-Type')).toBeNull();
  });

  it('serialises JSON bodies with Content-Type for writes', async () => {
    const spy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{"id":"o1"}', { status: 201 }));

    await api.createOrder({ customerId: 'c1', items: [{ productId: 'p1', quantity: 2 }] });
    const { url, init, headers } = lastCall(spy);
    expect(url).toBe('/api/orders');
    expect(init.method).toBe('POST');
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(JSON.parse(init.body as string)).toEqual({ customerId: 'c1', items: [{ productId: 'p1', quantity: 2 }] });
  });

  it('builds status/customer query string only for provided filters', async () => {
    const spy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response('[]', { status: 200 }));
    await api.listOrders();
    expect(lastCall(spy).url).toBe('/api/orders');
    await api.listOrders({ status: 'SHIPPED', customerId: 'c1' });
    expect(lastCall(spy).url).toBe('/api/orders?status=SHIPPED&customerId=c1');
    await api.listOrders({ status: '' });
    expect(lastCall(spy).url).toBe('/api/orders');
  });

  it('sends PATCH for status updates and DELETE for cancel', async () => {
    const spy = vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response('{}', { status: 200 }));
    await api.updateOrderStatus('o 1', 'CONFIRMED');
    expect(lastCall(spy).url).toBe('/api/orders/o%201/status');
    expect(lastCall(spy).init.method).toBe('PATCH');
    expect(JSON.parse(lastCall(spy).init.body as string)).toEqual({ status: 'CONFIRMED' });
  });

  it('maps problem+json to ApiError with field errors', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({ title: 'Validation failed', status: 400, detail: 'Request validation failed', errors: { sku: 'must not be blank' } }),
        { status: 400, headers: { 'Content-Type': 'application/problem+json' } },
      ),
    );

    const err = await api.createProduct({ sku: '', name: 'x', price: 1, stockQuantity: 1 }).catch((e: unknown) => e);
    expect(isApiError(err)).toBe(true);
    const e = err as ApiError;
    expect(e.status).toBe(400);
    expect(e.title).toBe('Validation failed');
    expect(e.message).toBe('Request validation failed');
    expect(e.fieldErrors).toEqual({ sku: 'must not be blank' });
  });

  it('falls back to text body / status text for non-JSON errors', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('Bad gateway', { status: 502, statusText: 'Bad Gateway' }));
    const e = (await request('/api/x').catch((x: unknown) => x)) as ApiError;
    expect(e.status).toBe(502);
    expect(e.message).toBe('Bad gateway');
    expect(e.fieldErrors).toEqual({});
  });

  it('reports network failures as status 0', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));
    const e = (await api.listCustomers().catch((x: unknown) => x)) as ApiError;
    expect(e).toBeInstanceOf(ApiError);
    expect(e.status).toBe(0);
    expect(e.message).toContain('Failed to fetch');
  });

  it('returns undefined for 204 No Content', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(null, { status: 204 }));
    await expect(api.cancelOrder('o1')).resolves.toBeUndefined();
  });

  it('errorMessage handles non-Error values', () => {
    expect(errorMessage(new Error('boom'))).toBe('boom');
    expect(errorMessage('plain')).toBe('plain');
  });
});

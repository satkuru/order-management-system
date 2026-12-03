import type {
  CreateOrderRequest,
  Customer,
  CustomerRequest,
  Order,
  OrderEvent,
  OrderStatus,
  ProblemDetail,
  Product,
  ProductRequest,
} from '../types';

export const API_BASE_URL: string = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');

/** Error thrown for any non-2xx response (or network failure, status 0). */
export class ApiError extends Error {
  readonly status: number;
  readonly title?: string;
  readonly detail?: string;
  readonly fieldErrors: Record<string, string>;
  readonly problem?: ProblemDetail;

  constructor(
    message: string,
    status: number,
    opts: { title?: string; detail?: string; fieldErrors?: Record<string, string>; problem?: ProblemDetail } = {},
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.title = opts.title;
    this.detail = opts.detail;
    this.fieldErrors = opts.fieldErrors ?? {};
    this.problem = opts.problem;
  }
}

export function isApiError(e: unknown): e is ApiError {
  return e instanceof ApiError;
}

/** Returns a user-facing message for any thrown value. */
export function errorMessage(e: unknown): string {
  if (e instanceof Error) return e.message;
  return String(e);
}

async function parseError(res: Response): Promise<ApiError> {
  const contentType = res.headers.get('content-type') ?? '';
  let problem: ProblemDetail | undefined;
  let text = '';
  try {
    if (contentType.includes('json')) {
      problem = (await res.json()) as ProblemDetail;
    } else {
      text = await res.text();
    }
  } catch {
    /* body unreadable — fall through */
  }
  const fieldErrors = problem?.errors && typeof problem.errors === 'object' ? problem.errors : {};
  const message =
    problem?.detail ||
    problem?.title ||
    text.trim() ||
    res.statusText ||
    `Request failed with status ${res.status}`;
  return new ApiError(message, res.status, {
    title: problem?.title,
    detail: problem?.detail,
    fieldErrors,
    problem,
  });
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  headers.set('Accept', 'application/json, application/problem+json');
  if (init.body != null && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let res: Response;
  try {
    res = await fetch(`${API_BASE_URL}${path}`, { ...init, headers });
  } catch (e) {
    throw new ApiError(`Network error: ${errorMessage(e)}`, 0);
  }

  if (!res.ok) throw await parseError(res);
  if (res.status === 204) return undefined as T;
  const body = await res.text();
  return (body ? JSON.parse(body) : undefined) as T;
}

const json = (body: unknown): string => JSON.stringify(body);

function query(params: Record<string, string | undefined | null>): string {
  const sp = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v) sp.set(k, v);
  const s = sp.toString();
  return s ? `?${s}` : '';
}

export const api = {
  // Customers
  listCustomers: () => request<Customer[]>('/api/customers'),
  getCustomer: (id: string) => request<Customer>(`/api/customers/${encodeURIComponent(id)}`),
  createCustomer: (body: CustomerRequest) =>
    request<Customer>('/api/customers', { method: 'POST', body: json(body) }),

  // Products
  listProducts: () => request<Product[]>('/api/products'),
  getProduct: (id: string) => request<Product>(`/api/products/${encodeURIComponent(id)}`),
  createProduct: (body: ProductRequest) =>
    request<Product>('/api/products', { method: 'POST', body: json(body) }),
  updateProduct: (id: string, body: ProductRequest) =>
    request<Product>(`/api/products/${encodeURIComponent(id)}`, { method: 'PUT', body: json(body) }),

  // Orders
  listOrders: (filter: { status?: OrderStatus | ''; customerId?: string } = {}) =>
    request<Order[]>(`/api/orders${query({ status: filter.status, customerId: filter.customerId })}`),
  getOrder: (id: string) => request<Order>(`/api/orders/${encodeURIComponent(id)}`),
  createOrder: (body: CreateOrderRequest) =>
    request<Order>('/api/orders', { method: 'POST', body: json(body) }),
  updateOrderStatus: (id: string, status: OrderStatus) =>
    request<Order>(`/api/orders/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: json({ status }),
    }),
  cancelOrder: (id: string) =>
    request<void>(`/api/orders/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  getOrderEvents: (id: string) =>
    request<OrderEvent[]>(`/api/orders/${encodeURIComponent(id)}/events`),
};

export type Api = typeof api;

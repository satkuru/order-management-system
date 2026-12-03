// Mirrors the API contract in docs/PROJECT_PLAN.md

export type UUID = string;

export const ORDER_STATUSES = ['CREATED', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED'] as const;
export type OrderStatus = (typeof ORDER_STATUSES)[number];

export interface Customer {
  id: UUID;
  name: string;
  email: string;
  createdAt: string;
}

export interface CustomerRequest {
  name: string;
  email: string;
}

export interface Product {
  id: UUID;
  sku: string;
  name: string;
  price: number;
  stockQuantity: number;
  createdAt: string;
}

export interface ProductRequest {
  sku: string;
  name: string;
  price: number;
  stockQuantity: number;
}

export interface OrderItem {
  id: UUID;
  productId: UUID;
  productName: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface Order {
  id: UUID;
  customerId: UUID;
  customerName?: string;
  status: OrderStatus;
  totalAmount: number;
  items: OrderItem[];
  createdAt: string;
  updatedAt: string;
}

export interface OrderItemRequest {
  productId: UUID;
  quantity: number;
}

export interface CreateOrderRequest {
  customerId: UUID;
  items: OrderItemRequest[];
}

export interface UpdateOrderStatusRequest {
  status: OrderStatus;
}

export type OrderEventType = 'ORDER_CREATED' | 'ORDER_STATUS_CHANGED' | 'ORDER_CANCELLED';

/** Entry of GET /api/orders/{id}/events (returned oldest first). */
export interface OrderEvent {
  eventId: UUID;
  eventType: OrderEventType;
  orderId: UUID;
  customerId: UUID;
  status: OrderStatus;
  totalAmount: number;
  occurredAt: string;
  receivedAt: string;
}

/** RFC 7807 problem details as returned by the backend. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  errors?: Record<string, string>;
}

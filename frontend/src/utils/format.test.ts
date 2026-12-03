import { describe, expect, it } from 'vitest';
import { formatCurrency, formatDateTime, humanize, roundMoney, shortId } from './format';
import { canTransition, nextStatuses } from './orderStatus';

describe('format utils', () => {
  it('formats currency', () => {
    expect(formatCurrency(59.98)).toBe('$59.98');
    expect(formatCurrency(0)).toBe('$0.00');
    expect(formatCurrency('12.5')).toBe('$12.50');
    expect(formatCurrency(undefined)).toBe('$0.00');
    expect(formatCurrency(Number.NaN)).toBe('$0.00');
  });

  it('handles invalid dates', () => {
    expect(formatDateTime(undefined)).toBe('—');
    expect(formatDateTime('not-a-date')).toBe('—');
    expect(formatDateTime('2026-12-03T10:00:00Z')).toMatch(/2026/);
  });

  it('humanizes enum values', () => {
    expect(humanize('CREATED')).toBe('Created');
    expect(humanize('ORDER_STATUS_CHANGED')).toBe('Order status changed');
  });

  it('shortens ids and rounds money', () => {
    expect(shortId('123e4567-e89b-12d3-a456-426614174000')).toBe('123e4567');
    expect(roundMoney(0.1 + 0.2)).toBe(0.3);
    expect(roundMoney(29.99 * 3)).toBe(89.97);
  });
});

describe('order status transitions', () => {
  it('follows the contract', () => {
    expect(nextStatuses('CREATED')).toEqual(['CONFIRMED', 'CANCELLED']);
    expect(nextStatuses('CONFIRMED')).toEqual(['SHIPPED', 'CANCELLED']);
    expect(nextStatuses('SHIPPED')).toEqual(['DELIVERED']);
    expect(nextStatuses('DELIVERED')).toEqual([]);
    expect(canTransition('SHIPPED', 'CANCELLED')).toBe(false);
  });
});

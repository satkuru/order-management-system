import { describe, expect, it } from 'vitest';
import { ORDER_STATUSES } from '../types';
import { ALLOWED_TRANSITIONS, STATUS_ACTION_LABEL, canTransition, isCancellable, nextStatuses } from './orderStatus';

describe('orderStatus', () => {
  it.each([
    ['CREATED', 'CONFIRMED', true],
    ['CREATED', 'CANCELLED', true],
    ['CREATED', 'SHIPPED', false],
    ['CREATED', 'DELIVERED', false],
    ['CONFIRMED', 'SHIPPED', true],
    ['CONFIRMED', 'CANCELLED', true],
    ['CONFIRMED', 'CREATED', false],
    ['SHIPPED', 'DELIVERED', true],
    ['SHIPPED', 'CANCELLED', false],
    ['DELIVERED', 'CANCELLED', false],
    ['CANCELLED', 'CREATED', false],
  ] as const)('%s -> %s allowed=%s', (from, to, allowed) => {
    expect(canTransition(from, to)).toBe(allowed);
  });

  it('only CREATED and CONFIRMED are cancellable', () => {
    expect(ORDER_STATUSES.filter(isCancellable)).toEqual(['CREATED', 'CONFIRMED']);
  });

  it('terminal states have no next statuses', () => {
    expect(nextStatuses('DELIVERED')).toEqual([]);
    expect(nextStatuses('CANCELLED')).toEqual([]);
  });

  it('defines a transition list and an action label for every status', () => {
    for (const s of ORDER_STATUSES) {
      expect(ALLOWED_TRANSITIONS[s]).toBeDefined();
      expect(STATUS_ACTION_LABEL[s]).toBeTruthy();
    }
    expect(STATUS_ACTION_LABEL.CANCELLED).toBe('Cancel order');
  });
});

import { describe, it, expect, vi } from 'vitest';
import {
  computeServerSkew,
  computeRemainingSeconds,
  formatTimeRemaining,
  SerializedSaveQueue
} from '../examTimer';

describe('Exam Timer and Queue Utilities', () => {
  it('calculates server time skew correctly', () => {
    const fixedClientNow = 1700000000000;
    const serverTimeIso = new Date(1700000005000).toISOString(); // 5 seconds ahead
    const skew = computeServerSkew(serverTimeIso, fixedClientNow);
    expect(skew).toBe(5000);
  });

  it('computes remaining seconds taking skew into account', () => {
    const mockNow = 1700000000000;
    vi.spyOn(Date, 'now').mockReturnValue(mockNow);

    // Client skew: +5s ahead. Synced now: 1700000005000
    // Deadline: 65 seconds after synced now -> 1700000070000
    const deadlineIso = new Date(mockNow + 70000).toISOString();
    const skew = 5000;

    const remaining = computeRemainingSeconds(deadlineIso, skew);
    expect(remaining).toBe(65);

    vi.restoreAllMocks();
  });

  it('formats remaining seconds into mm:ss with proper padding', () => {
    expect(formatTimeRemaining(0)).toBe('00:00');
    expect(formatTimeRemaining(59)).toBe('00:59');
    expect(formatTimeRemaining(60)).toBe('01:00');
    expect(formatTimeRemaining(365)).toBe('06:05');
  });

  it('serializes async save calls in FIFO sequence and flushes', async () => {
    const queue = new SerializedSaveQueue();
    const order: number[] = [];

    const task1 = () =>
      new Promise<void>((resolve) => {
        setTimeout(() => {
          order.push(1);
          resolve();
        }, 30);
      });

    const task2 = () =>
      new Promise<void>((resolve) => {
        setTimeout(() => {
          order.push(2);
          resolve();
        }, 10);
      });

    const p1 = queue.enqueue(task1);
    const p2 = queue.enqueue(task2);

    await queue.flush();
    await Promise.all([p1, p2]);

    expect(order).toEqual([1, 2]);
  });
});

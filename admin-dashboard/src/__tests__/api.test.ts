import { describe, expect, it } from 'vitest';
import { extractErrorMessage } from '../lib/api';

describe('Admin Dashboard API helpers', () => {
  it('formats standard errors cleanly', () => {
    expect(extractErrorMessage(new Error('Network down'))).toBe('Network down');
    expect(extractErrorMessage('unknown')).toBe('Unexpected error occurred.');
  });
});

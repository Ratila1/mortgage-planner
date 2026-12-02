import { afterEach, describe, expect, it, vi } from 'vitest';
import { httpApi } from './http';

describe('httpApi.listNotifications', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('unwraps the paginated API response and normalizes legacy notification types', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      content: [{
        id: 'notification-1',
        type: 'scenario.recalculated',
        title: 'Сценарий пересчитан',
        body: 'Ставка изменилась',
        read: false,
        createdAt: '2026-01-01T00:00:00Z',
      }],
      totalElements: 1,
      totalPages: 1,
    }), { status: 200 })));

    await expect(httpApi.listNotifications()).resolves.toEqual([{
      id: 'notification-1',
      type: 'SCENARIO_RECALCULATED',
      title: 'Сценарий пересчитан',
      payload: { message: 'Ставка изменилась' },
      read: false,
      createdAt: '2026-01-01T00:00:00Z',
    }]);
  });
});

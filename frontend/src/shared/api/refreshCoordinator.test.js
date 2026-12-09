import { describe, expect, it, vi } from 'vitest'
import { createRefreshCoordinator } from '@/shared/api/refreshCoordinator.js'

// Minimal stand-ins for Web Locks (serialises callbacks) and BroadcastChannel (delivers to peers).
const fakeLocks = () => {
  let tail = Promise.resolve()
  return {
    request: (_name, cb) => {
      const run = tail.then(cb)
      tail = run.catch(() => {})
      return run
    },
  }
}

const fakeBus = () => {
  const members = []
  return () => {
    const me = {
      onmessage: null,
      postMessage: (data) =>
        members.filter((m) => m !== me).forEach((m) => m.onmessage?.({ data })),
    }
    members.push(me)
    return me
  }
}

describe('createRefreshCoordinator', () => {
  it('shares one request between concurrent callers in the same tab', async () => {
    const refresh = vi.fn().mockResolvedValue('t1')
    const c = createRefreshCoordinator({ refresh, locks: fakeLocks(), channel: null })

    const results = await Promise.all([c.refresh(), c.refresh(), c.refresh()])

    expect(results).toEqual(['t1', 't1', 't1'])
    expect(refresh).toHaveBeenCalledTimes(1)
  })

  it('allows a new refresh once the previous one settled', async () => {
    const refresh = vi.fn().mockResolvedValueOnce('a').mockResolvedValueOnce('b')
    const c = createRefreshCoordinator({ refresh, locks: fakeLocks(), channel: null })

    expect(await c.refresh()).toBe('a')
    expect(await c.refresh()).toBe('b')
  })

  it('lets the next call retry after a failure', async () => {
    const refresh = vi.fn().mockRejectedValueOnce(new Error('401')).mockResolvedValueOnce('ok')
    const c = createRefreshCoordinator({ refresh, locks: fakeLocks(), channel: null })

    await expect(c.refresh()).rejects.toThrow('401')
    expect(await c.refresh()).toBe('ok')
  })

  it('a second tab reuses the token the first tab just obtained instead of rotating again', async () => {
    const locks = fakeLocks()
    const channelFor = fakeBus()
    let clock = 0
    const now = () => clock
    const refreshA = vi.fn(async () => {
      clock += 5
      return 'fresh'
    })
    const refreshB = vi.fn().mockResolvedValue('would-be-reuse')
    const tabA = createRefreshCoordinator({ refresh: refreshA, locks, channel: channelFor(), now })
    const tabB = createRefreshCoordinator({ refresh: refreshB, locks, channel: channelFor(), now })

    // Both tabs hit a 401 at the same moment; the lock lets A go first.
    const [a, b] = await Promise.all([tabA.refresh(), tabB.refresh()])

    expect(a).toBe('fresh')
    expect(b).toBe('fresh')
    expect(refreshB).not.toHaveBeenCalled()
  })

  it('propagates logout to other tabs', () => {
    const channelFor = fakeBus()
    const a = createRefreshCoordinator({
      refresh: vi.fn(),
      locks: fakeLocks(),
      channel: channelFor(),
    })
    const b = createRefreshCoordinator({
      refresh: vi.fn(),
      locks: fakeLocks(),
      channel: channelFor(),
    })
    const onLogout = vi.fn()
    b.onRemoteLogout(onLogout)

    a.announceLogout()

    expect(onLogout).toHaveBeenCalledOnce()
  })
})

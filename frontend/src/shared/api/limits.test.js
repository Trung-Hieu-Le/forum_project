import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/shared/api/http.js', () => ({ default: { get: vi.fn() } }))

import api from '@/shared/api/http.js'
import { DEFAULT_LIMITS, limits, loadLimits, inRange, matchesPhone } from '@/shared/api/limits.js'

describe('limits', () => {
  beforeEach(() => {
    Object.assign(limits, structuredClone(DEFAULT_LIMITS))
  })

  it('takes the numbers published by the server', async () => {
    api.get.mockResolvedValue({ data: { data: { username: { min: 5, max: 40 } } } })

    await loadLimits()

    expect(limits.username).toEqual({ min: 5, max: 40 })
    expect(limits.fullname).toEqual(DEFAULT_LIMITS.fullname)
  })

  it('keeps the defaults when the request fails', async () => {
    api.get.mockRejectedValue(new Error('offline'))

    await loadLimits()

    expect(limits.username).toEqual(DEFAULT_LIMITS.username)
  })

  it('checks a length against a range', () => {
    expect(inRange('abc', limits.username)).toBe(true)
    expect(inRange('ab', limits.username)).toBe(false)
    expect(inRange('x'.repeat(31), limits.username)).toBe(false)
  })

  it('accepts an empty phone and rejects letters', () => {
    expect(matchesPhone('')).toBe(true)
    expect(matchesPhone('+84901234567')).toBe(true)
    expect(matchesPhone('abc')).toBe(false)
  })
})

import { describe, expect, it } from 'vitest'
import { isExpired } from './jwt.js'

const tokenWithExp = (exp) => `h.${btoa(JSON.stringify({ exp }))}.s`

describe('isExpired', () => {
  const now = Date.parse('2026-01-01T00:00:00Z')
  const seconds = (offset) => now / 1000 + offset

  it('is false while the token has time left', () => {
    expect(isExpired(tokenWithExp(seconds(300)), { now })).toBe(false)
  })

  it('is true once the token has expired or is within the skew', () => {
    expect(isExpired(tokenWithExp(seconds(-1)), { now })).toBe(true)
    expect(isExpired(tokenWithExp(seconds(5)), { now })).toBe(true)
  })

  it('treats a missing or malformed token as expired', () => {
    expect(isExpired(null)).toBe(true)
    expect(isExpired('not-a-jwt')).toBe(true)
    expect(isExpired(tokenWithExp('soon'), { now })).toBe(true)
  })
})

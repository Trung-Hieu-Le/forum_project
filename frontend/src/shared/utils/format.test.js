import { describe, expect, it } from 'vitest'
import { wasEdited } from './format.js'

describe('wasEdited', () => {
  it('is false when updated within the save itself', () => {
    expect(wasEdited('2026-12-09T16:02:00.100', '2026-12-09T16:02:00.350')).toBe(false)
    expect(wasEdited('2026-12-09T16:02:00', '2026-12-09T16:02:00')).toBe(false)
  })
  it('is true for a later update', () => {
    expect(wasEdited('2026-12-09T16:02:00', '2026-12-09T16:05:00')).toBe(true)
  })
  it('is false without timestamps', () => {
    expect(wasEdited(null, null)).toBe(false)
  })
})

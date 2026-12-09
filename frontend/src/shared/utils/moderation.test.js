import { describe, expect, it } from 'vitest'
import { canManageContent, canRestoreHidden } from './moderation.js'

const author = { id: 1, role: 'USER' }
const moderator = { id: 2, role: 'MODERATOR' }
const admin = { id: 3, role: 'ADMIN' }

describe('canRestoreHidden', () => {
  it('lets the author and any staff restore what the author hid', () => {
    for (const actor of [author, moderator, admin]) {
      expect(canRestoreHidden({ actor, ownerId: 1, hiddenByRole: null })).toBe(true)
    }
  })

  it('does not let another regular user restore it', () => {
    expect(
      canRestoreHidden({ actor: { id: 9, role: 'USER' }, ownerId: 1, hiddenByRole: null })
    ).toBe(false)
  })

  it('keeps the author out of a staff hide', () => {
    expect(canRestoreHidden({ actor: author, ownerId: 1, hiddenByRole: 'MODERATOR' })).toBe(false)
    expect(canRestoreHidden({ actor: author, ownerId: 1, hiddenByRole: 'ADMIN' })).toBe(false)
  })

  it('lets an admin undo a moderator but not the reverse', () => {
    expect(canRestoreHidden({ actor: admin, ownerId: 1, hiddenByRole: 'MODERATOR' })).toBe(true)
    expect(canRestoreHidden({ actor: moderator, ownerId: 1, hiddenByRole: 'ADMIN' })).toBe(false)
    expect(canRestoreHidden({ actor: moderator, ownerId: 1, hiddenByRole: 'MODERATOR' })).toBe(true)
  })

  it('denies when nobody is signed in', () => {
    expect(canRestoreHidden({ actor: null, ownerId: 1, hiddenByRole: null })).toBe(false)
  })
})

describe('canManageContent', () => {
  it('lets the author manage their own content whatever the role', () => {
    for (const actor of [author, moderator, admin]) {
      expect(canManageContent({ actor, ownerId: actor.id, ownerRole: actor.role })).toBe(true)
    }
  })

  it('lets staff manage equal or lower roles only', () => {
    expect(canManageContent({ actor: moderator, ownerId: 1, ownerRole: 'USER' })).toBe(true)
    expect(canManageContent({ actor: moderator, ownerId: 9, ownerRole: 'MODERATOR' })).toBe(true)
    expect(canManageContent({ actor: moderator, ownerId: 3, ownerRole: 'ADMIN' })).toBe(false)
    expect(canManageContent({ actor: admin, ownerId: 2, ownerRole: 'MODERATOR' })).toBe(true)
  })

  it('never lets a regular user manage someone else content', () => {
    expect(canManageContent({ actor: author, ownerId: 2, ownerRole: 'USER' })).toBe(false)
    expect(canManageContent({ actor: null, ownerId: 1, ownerRole: 'USER' })).toBe(false)
  })
})

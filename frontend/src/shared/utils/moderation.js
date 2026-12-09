const RANK = { USER: 0, MODERATOR: 1, ADMIN: 2 }

/**
 * Mirrors the backend rule for restoring hidden content (the server stays the authority and answers 403):
 * content hidden by its author can be restored by the author or any staff; content hidden by staff needs an
 * equal or higher role, so neither the author nor a moderator can undo an admin's hide.
 */
export function canRestoreHidden({ actor, ownerId, hiddenByRole }) {
  if (!actor) return false
  const actorRank = RANK[actor.role] ?? 0
  if (!hiddenByRole) {
    return Number(actor.id) === Number(ownerId) || actorRank > 0
  }
  return actorRank >= (RANK[hiddenByRole] ?? 0)
}

/**
 * Whether {@code actor} may edit, hide/show or delete content written by {@code owner}: the author always,
 * otherwise only staff whose role is at least the author's (a moderator cannot touch an admin's content).
 * Mirrors {@code ThreadPolicy.requireNotOutranked}; the server stays the authority and answers 403.
 */
export function canManageContent({ actor, ownerId, ownerRole }) {
  if (!actor) return false
  if (Number(actor.id) === Number(ownerId)) return true
  // Unknown owner role: deny rather than guess; the server would answer 403 anyway.
  if (!(ownerRole in RANK)) return false
  const actorRank = RANK[actor.role] ?? 0
  return actorRank > 0 && actorRank >= RANK[ownerRole]
}

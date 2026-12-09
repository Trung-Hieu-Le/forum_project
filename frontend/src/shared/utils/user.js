export function isSameUser(currentUserId, ownerId) {
  if (currentUserId == null || ownerId == null) return false
  return Number(currentUserId) === Number(ownerId)
}

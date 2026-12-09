/**
 * True when the access token is missing, unreadable or about to expire. Only the `exp` claim is read, for
 * deciding when to refresh; the server remains the one that validates the token.
 */
export function isExpired(token, { skewMs = 10_000, now = Date.now() } = {}) {
  if (!token) return true
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const { exp } = JSON.parse(atob(payload))
    return typeof exp !== 'number' || exp * 1000 - skewMs <= now
  } catch {
    return true
  }
}

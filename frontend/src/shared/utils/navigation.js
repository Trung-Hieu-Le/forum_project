/**
 * Only allow same-origin relative paths (blocks protocol-relative //evil.com).
 */
export function safeInternalPath(path, fallback = '/home') {
  if (typeof path !== 'string' || !path.startsWith('/') || path.startsWith('//')) {
    return fallback
  }
  return path
}

/**
 * Waits until `minMs` has elapsed since `startedAt` (no extra wait if it already has).
 * @param {number} startedAt - Date.now() at the start
 * @param {number} minMs
 */
export function waitRemaining(startedAt, minMs) {
  const remaining = minMs - (Date.now() - startedAt)
  return remaining > 0
    ? new Promise((resolve) => setTimeout(resolve, remaining))
    : Promise.resolve()
}

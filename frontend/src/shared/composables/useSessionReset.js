/**
 * Every Pinia store registers itself here (via {@link sessionResetPlugin}), so a logout or a lost
 * session can wipe ALL per-user state in one call. Without it the next user to sign in on the same
 * tab would briefly see the previous user's threads, comments, notifications and admin data.
 *
 * A store can define an `onSessionReset()` action to clean up what `$reset()` cannot reach
 * (e.g. module-level request counters that guard against late responses).
 */
const stores = new Set()

/** Pinia plugin: `pinia.use(sessionResetPlugin)`. */
export function sessionResetPlugin({ store }) {
  stores.add(store)
}

/** Reset every registered store except those whose `$id` is listed in `except`. */
export function resetAllStores({ except = [] } = {}) {
  for (const store of stores) {
    if (except.includes(store.$id)) continue
    store.$reset()
    store.onSessionReset?.()
  }
}

/** Test helper: forget every registered store (a fresh Pinia per test). */
export function clearRegisteredStores() {
  stores.clear()
}

export function useSessionReset() {
  return { resetAllStores }
}

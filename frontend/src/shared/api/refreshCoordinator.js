/**
 * Makes sure only ONE refresh request is in flight, within a tab and across tabs.
 *
 * Refresh tokens rotate, so two concurrent refreshes with the same cookie look like token theft to the
 * server and end the whole session. Within a tab we share one promise; across tabs a Web Lock serialises
 * the calls and a BroadcastChannel hands the winner's fresh access token to the tabs that were waiting.
 */
export function createRefreshCoordinator({
  refresh,
  locks = globalThis.navigator?.locks,
  channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('forum-auth'),
  now = () => Date.now(),
  lockName = 'forum-refresh',
}) {
  let inflight = null
  let remote = null // newest { token, at } announced by another tab
  const logoutListeners = new Set()
  const tokenListeners = new Set()

  if (channel) {
    channel.onmessage = ({ data }) => {
      if (data?.type === 'token') {
        remote = { token: data.token, at: data.at }
        tokenListeners.forEach((fn) => fn(data.token))
      } else if (data?.type === 'logout') {
        logoutListeners.forEach((fn) => fn())
      }
    }
  }

  const run = async (startedAt) => {
    // Another tab refreshed while we waited for the lock: use its token instead of rotating again.
    if (remote && remote.at >= startedAt) return remote.token
    const token = await refresh()
    channel?.postMessage({ type: 'token', token, at: now() })
    return token
  }

  return {
    /** Resolves with a fresh access token or rejects when the session is gone. */
    refresh() {
      if (!inflight) {
        const startedAt = now()
        const task = locks ? locks.request(lockName, () => run(startedAt)) : run(startedAt)
        inflight = Promise.resolve(task).finally(() => {
          inflight = null
        })
      }
      return inflight
    },
    announceLogout() {
      channel?.postMessage({ type: 'logout' })
    },
    onRemoteToken(fn) {
      tokenListeners.add(fn)
    },
    onRemoteLogout(fn) {
      logoutListeners.add(fn)
    },
  }
}

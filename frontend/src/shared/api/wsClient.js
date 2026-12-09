import { Client } from '@stomp/stompjs'

let client = null

/** `/ws` (relative, from .env) -> `ws(s)://host/ws`. Native WebSocket needs an absolute URL. */
function brokerUrl() {
  const url = new URL(import.meta.env.VITE_WS_URL || '/ws', window.location.href)
  url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
  return url.toString()
}

/**
 * The server closes a socket when its access token expires. stompjs then reconnects on its own, so the token
 * is looked up again before every attempt (`getToken`, which may refresh it) instead of reusing the stale one.
 *
 * @param {string} token
 * @param {{ onMessage?: (payload: object) => void, onConnected?: () => void,
 *   getToken?: () => Promise<string | null> | string | null }} [handlers]
 */
export function connectInboxSocket(token, handlers = {}) {
  const { onMessage, onConnected, getToken } = handlers
  disconnectInboxSocket()
  if (!token) return

  client = new Client({
    brokerURL: brokerUrl(),
    connectHeaders: {
      Authorization: `Bearer ${token}`,
    },
    beforeConnect: async (stomp) => {
      const latest = getToken ? await getToken() : token
      if (latest) {
        stomp.connectHeaders = { Authorization: `Bearer ${latest}` }
      }
    },
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      client.subscribe('/user/queue/notifications', (message) => {
        if (!message.body) return
        try {
          onMessage?.(JSON.parse(message.body))
        } catch (error) {
          console.error('Failed to parse inbox notification', error)
        }
      })
      onConnected?.()
    },
    onStompError: (frame) => {
      console.error('STOMP error', frame.headers['message'], frame.body)
    },
  })

  client.activate()
}

export function disconnectInboxSocket() {
  if (!client) return
  const current = client
  client = null
  current.deactivate()
}

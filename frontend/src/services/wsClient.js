import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

let client = null

/**
 * @param {string} token
 * @param {{ onMessage?: (payload: object) => void, onConnected?: () => void }} [handlers]
 */
export function connectInboxSocket(token, handlers = {}) {
  const { onMessage, onConnected } = handlers
  disconnectInboxSocket()
  if (!token) return

  client = new Client({
    webSocketFactory: () => new SockJS('/ws'),
    connectHeaders: {
      Authorization: `Bearer ${token}`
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
    }
  })

  client.activate()
}

export function disconnectInboxSocket() {
  if (!client) return
  const current = client
  client = null
  current.deactivate()
}

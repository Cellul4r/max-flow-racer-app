import type { Page, WebSocketRoute } from '@playwright/test'

/**
 * Answers /api/live like the backend's STOMP broker, so a page can be sent live events. Simulated:
 * it accepts every connection and subscription.
 */
export async function serveLive(page: Page) {
  let socket: WebSocketRoute | null = null
  let down = false
  const subscriptions = new Map<string, string>()
  const frame = (command: string, headers: Record<string, string>, body = '') =>
    `${command}\n${Object.entries(headers).map(([key, value]) => `${key}:${value}\n`).join('')}\n${body}\0`

  await page.routeWebSocket('**/api/live', route => {
    if (down) return void route.close()
    socket = route
    subscriptions.clear()
    route.onMessage(message => {
      const [command, ...lines] = String(message).split('\n')
      const header = (name: string) => lines.find(line => line.startsWith(`${name}:`))?.slice(name.length + 1) ?? ''
      if (command === 'CONNECT' || command === 'STOMP') route.send(frame('CONNECTED', { version: '1.2', 'heart-beat': '0,0' }))
      if (command === 'SUBSCRIBE') subscriptions.set(header('destination'), header('id'))
    })
  })

  return {
    topics: () => [...subscriptions.keys()].toSorted(),
    send(topic: string, type: string, data: object) {
      const body = JSON.stringify({ type, gameId: 10, serverTime: new Date().toISOString(), data })
      socket!.send(frame('MESSAGE', { destination: topic, subscription: subscriptions.get(topic)!, 'message-id': '1' }, body))
    },
    /** Cuts the connection and turns away every new one until `restore()`. */
    drop() {
      down = true
      subscriptions.clear()
      void socket!.close()
    },
    restore() {
      down = false
    },
    refuse(message: string) {
      socket!.send(frame('ERROR', { message }))
      void socket!.close()
    },
  }
}

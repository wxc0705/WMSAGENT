let socket = null
let reconnectTimer = null
let manualClose = false
let activeToken = ''
let messageHandler = null
let reconnectAttempts = 0

const MIN_RECONNECT_DELAY = 3000
const MAX_RECONNECT_DELAY = 30000

const buildSocketUrl = (token) => {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws/notifications?token=${encodeURIComponent(token)}`
}

const clearReconnect = () => {
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
}

const scheduleReconnect = () => {
  clearReconnect()
  if (manualClose || !localStorage.getItem('token')) return
  reconnectAttempts += 1
  const delay = Math.min(MIN_RECONNECT_DELAY * reconnectAttempts, MAX_RECONNECT_DELAY)
  reconnectTimer = setTimeout(() => connectNotificationSocket(messageHandler), delay)
}

export const connectNotificationSocket = (onMessage) => {
  const token = localStorage.getItem('token')
  if (!token) return

  messageHandler = onMessage
  if (socket && activeToken === token && [WebSocket.CONNECTING, WebSocket.OPEN].includes(socket.readyState)) {
    return
  }

  closeNotificationSocket()
  manualClose = false
  activeToken = token
  socket = new WebSocket(buildSocketUrl(token))

  socket.onmessage = (event) => {
    try {
      const payload = JSON.parse(event.data)
      messageHandler?.(payload)
    } catch (error) {
      console.warn('notification parse failed', error)
    }
  }

  socket.onopen = () => {
    reconnectAttempts = 0
  }

  socket.onclose = scheduleReconnect
  socket.onerror = () => {
    socket?.close()
  }
}

export const closeNotificationSocket = () => {
  manualClose = true
  clearReconnect()
  if (socket) {
    socket.onclose = null
    socket.close()
    socket = null
  }
  activeToken = ''
  reconnectAttempts = 0
}

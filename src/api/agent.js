import axios, { clearAuthAndRedirect } from '../utils/axios.js'
import { unwrapResult } from '../utils/apiResult.js'

const AGENT_REQUEST_TIMEOUT = 600000

export const deleteAgentConversation = (conversationId) => {
  return axios
    .delete(`/agent/conversations/${conversationId}`, { timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const uploadAgentDocument = ({ file }) => {
  const formData = new FormData()
  formData.append('file', file)

  return axios
    .post('/agent/documents/upload', formData, {
      timeout: 120000,
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    .then(response => unwrapResult(response, {}))
}

export const fetchAgentTraces = (params = {}) => {
  return axios
    .get('/agent/traces', { params, timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, []))
}

export const fetchAgentTraceDetail = (id) => {
  return axios
    .get(`/agent/traces/${id}`, { timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const getInventoryAiAnalysis = (params = {}) => {
  return axios
    .get('/agent/scene/inventory/analyze', { params, timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const getReportsAiSummary = (params = {}) => {
  return axios
    .get('/agent/scene/reports/summary', { params, timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const getPurchaseAiReplenishment = () => {
  return axios
    .get('/agent/scene/purchase/replenishment', { timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const getSalesAiStockRisk = () => {
  return axios
    .get('/agent/scene/sales/stock-risk', { timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const getDashboardAiAlerts = () => {
  return axios
    .get('/agent/scene/dashboard/alerts', { timeout: AGENT_REQUEST_TIMEOUT })
    .then(response => unwrapResult(response, {}))
}

export const streamChatWithAgent = async (payload, handlers = {}) => {
  return streamAgentText('/api/agent/chat/stream', payload, handlers)
}

const streamAgentText = async (url, payload, handlers = {}) => {
  const token = localStorage.getItem('token')
  const response = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    signal: handlers.signal,
    body: JSON.stringify(payload)
  }).catch(error => {
    if (error?.name === 'AbortError') {
      error.__aborted = true
    }
    throw error
  })

  if (!response.ok) {
    if (response.status === 401) {
      clearAuthAndRedirect()
    }
    throw new Error(await readErrorMessage(response))
  }

  const contentType = response.headers.get('Content-Type') || ''
  if (contentType.includes('application/json')) {
    throw new Error(await readErrorMessage(response))
  }

  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const conversationId = response.headers.get('X-Conversation-Id')
  if (conversationId) {
    handlers.onMeta?.({ conversationId: Number(conversationId) || conversationId })
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')

  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      const chunk = decoder.decode(value, { stream: true })
      if (chunk) {
        handlers.onChunk?.(chunk)
      }
    }

    const rest = decoder.decode()
    if (rest) {
      handlers.onChunk?.(rest)
    }
  } catch (error) {
    if (error?.name === 'AbortError') {
      error.__aborted = true
    }
    throw error
  }
  handlers.onDone?.({ conversationId: Number(conversationId) || conversationId || null })
}

const readErrorMessage = async (response) => {
  try {
    const body = await response.json()
    return body?.message || `请求失败：${response.status}`
  } catch (error) {
    return `请求失败：${response.status}`
  }
}

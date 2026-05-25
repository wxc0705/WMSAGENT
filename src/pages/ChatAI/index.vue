<template>
  <div class="chat-ai-page">
    <aside class="chat-ai-sidebar">
      <div class="sidebar-top">
        <button class="new-chat-btn" type="button" @click="startNewChat">
          <el-icon>
            <Plus />
          </el-icon>
          <span>新会话</span>
        </button>
      </div>

      <div v-if="canUploadDocument" class="upload-panel">
        <div class="panel-label">知识库文档</div>
        <input ref="uploadInputRef" class="file-input" type="file"
          accept=".txt,.md,.markdown,.csv,.json,.log,.sql,.yaml,.yml,.xml" @change="handleDocumentUpload" />
        <button class="upload-btn" type="button" :disabled="uploadingDocument" @click="triggerDocumentUpload">
          <el-icon>
            <Upload />
          </el-icon>
          <span>{{ uploadingDocument ? '上传中' : '上传文档' }}</span>
        </button>
        <div v-if="uploadHint" class="upload-hint">{{ uploadHint }}</div>
      </div>

      <div class="session-panel">
        <div class="panel-label">当前会话</div>
        <div class="session-id">{{ conversationId ? `#${conversationId}` : '未创建' }}</div>
      </div>

      <div class="history-panel">
        <div class="panel-label">历史会话</div>
        <div v-if="sessionList.length === 0" class="session-empty">暂无会话</div>
        <div v-for="session in sessionList" :key="session.id" class="session-item"
          :class="{ active: session.id === activeSessionId }" role="button" tabindex="0" @click="selectSession(session)"
          @keydown.enter.prevent="selectSession(session)" @keydown.space.prevent="selectSession(session)">
          <div class="session-content">
            <span class="session-title">{{ session.title }}</span>
            <span class="session-meta">
              {{ session.conversationId ? `#${session.conversationId}` : '未创建' }} · {{
                formatSessionTime(session.updatedAt) }}
            </span>
          </div>
          <button class="session-delete" type="button" :disabled="loading" aria-label="删除会话"
            @click.stop="handleDeleteSession(session)">
            <el-icon>
              <Delete />
            </el-icon>
          </button>
        </div>
      </div>
    </aside>

    <section class="chat-ai-main">
      <header class="chat-header">
        <div>
          <h1>AI 助手</h1>
          <p>WMS 业务问答与数据查询</p>
        </div>
        <button class="clear-btn" type="button" :disabled="loading || messages.length === 0" @click="clearMessages">
          <el-icon>
            <Delete />
          </el-icon>
          <span>清屏</span>
        </button>
      </header>

      <div ref="messageListRef" class="message-list">
        <div v-if="messages.length === 0" class="empty-state">
          <div class="empty-icon">
            <el-icon>
              <MagicStick />
            </el-icon>
          </div>
          <h2>今天想查点什么？</h2>
          <div class="empty-helper">{{ assistantDescription }}</div>
          <div class="empty-prompts">
            <button v-for="item in quickPrompts.slice(0, 4)" :key="item.text" type="button"
              :class="{ alert: item.alert }" @click="usePrompt(item)">
              <span class="prompt-icon">
                <el-icon>
                  <component :is="item.icon" />
                </el-icon>
              </span>
              <span class="prompt-copy">
                <strong>{{ item.title }}</strong>
                <span>{{ item.text }}</span>
              </span>
            </button>
          </div>
        </div>

        <div v-for="message in messages" :key="message.id" class="message-row" :class="`message-${message.role}`">
          <div class="avatar" :class="message.role">
            <span>{{ message.role === 'user' ? userInitial : 'AI' }}</span>
          </div>
          <div class="message-body">
            <div class="message-meta">{{ message.role === 'user' ? username : 'AI 助手' }}</div>
            <div v-if="message.content" class="message-bubble">
              {{ message.content }}
            </div>
            <div v-else-if="message.id === streamingMessageId" class="message-bubble thinking">
              <span></span>
              <span></span>
              <span></span>
            </div>
            <button v-if="message.role === 'assistant' && message.content" class="copy-btn" type="button"
              @click="copyMessage(message.content)">
              <el-icon>
                <CopyDocument />
              </el-icon>
              <span>复制</span>
            </button>
          </div>
        </div>

        <div v-if="loading && !streamingMessageId" class="message-row message-assistant">
          <div class="avatar assistant"><span>AI</span></div>
          <div class="message-body">
            <div class="message-meta">AI 助手</div>
            <div class="message-bubble thinking">
              <span></span>
              <span></span>
              <span></span>
            </div>
          </div>
        </div>
      </div>

      <footer class="composer-wrap">
        <div v-if="canRegenerate" class="composer-toolbar">
          <button v-if="canRegenerate" class="regenerate-btn" type="button" @click="regenerateLastResponse">
            <el-icon>
              <RefreshRight />
            </el-icon>
            <span>重新生成</span>
          </button>
        </div>
        <div class="composer">
          <el-input v-model="inputMessage" type="textarea" :autosize="{ minRows: 1, maxRows: 8 }" resize="none"
            :placeholder="inputPlaceholder" :disabled="loading" @keydown.enter.exact.prevent="sendMessage"
            @paste="handlePaste" />
          <button v-if="loading" class="stop-btn" type="button" @click="stopGeneration">
            <el-icon>
              <CircleCloseFilled />
            </el-icon>
          </button>
          <button v-else class="send-btn" :class="{ ready: canSend }" type="button" :disabled="!canSend"
            @click="sendMessage">
            <el-icon>
              <Promotion />
            </el-icon>
          </button>
        </div>
        <div class="composer-hint">{{ loading ? 'Agent 正在查询，可随时停止' : 'Enter 发送，Shift + Enter 换行' }}</div>
      </footer>
    </section>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref, shallowRef, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Box,
  CircleCloseFilled,
  CopyDocument,
  DataAnalysis,
  Delete,
  MagicStick,
  Plus,
  Promotion,
  RefreshRight,
  ShoppingCart,
  Upload,
  Van
} from '@element-plus/icons-vue'
import { deleteAgentConversation, streamChatWithAgent, uploadAgentDocument } from '../../api/agent.js'
import { hasActionPermission } from '../../utils/permission.js'

const username = ref(localStorage.getItem('username') || '我')
const currentUserKey = localStorage.getItem('userId') || username.value || 'current'
const chatStateStorageKey = `wms-chat-ai-state:${currentUserKey}`
const legacyChatStateStorageKey = 'wms-chat-ai-state'
const conversationId = ref(null)
const createDraftSessionId = () => `draft-${Date.now()}-${Math.random().toString(16).slice(2)}`
const activeSessionId = ref(createDraftSessionId())
const inputMessage = ref('')
const loading = ref(false)
const uploadingDocument = ref(false)
const streamingMessageId = ref(null)
const messages = ref([])
const sessions = ref([])
const messageListRef = ref(null)
const uploadInputRef = ref(null)
const uploadHint = ref('')
const activeAbortController = shallowRef(null)
const activeStreamRenderer = shallowRef(null)

const quickPrompts = [
  { title: '库存预警', text: '哪些商品库存不足？', icon: Box, alert: true },
  { title: '销售出库', text: '销售出库库存不足怎么办？', icon: Van },
  { title: '采购流程', text: '采购单审核通过后下一步做什么？', icon: ShoppingCart },
  { title: '入库统计', text: '最近一个星期有没有入库商品？', icon: DataAnalysis },
  { title: '库存调拨', text: '库存调拨完整流程是什么？', icon: Box },
  { title: '仓库库存', text: '告诉我合肥一号仓的库存总量有多少？', icon: DataAnalysis },
  { title: '商品查询', text: '文件夹库存还有多少？', icon: Box }
]

const userInitial = computed(() => {
  const name = username.value || '我'
  return name.slice(0, 1).toUpperCase()
})

const canSend = computed(() => inputMessage.value.trim().length > 0 && !loading.value)
const canRegenerate = computed(() => {
  if (loading.value || messages.value.length === 0) return false
  const lastAssistantIndex = [...messages.value].reverse().findIndex(message => message.role === 'assistant' && message.content)
  const lastUserIndex = [...messages.value].reverse().findIndex(message => message.role === 'user')
  return lastAssistantIndex >= 0 && lastUserIndex >= 0
})
const canUploadDocument = computed(() => hasActionPermission('chatAI', 'upload'))
const assistantDescription = '可直接问业务流程，也可以查询库存、订单、供应商、商品和统计数据'
const inputPlaceholder = '输入业务问题或数据查询'
const sessionList = computed(() => {
  return [...sessions.value].sort((left, right) => (right.updatedAt || 0) - (left.updatedAt || 0))
})

const buildMessage = (role, content) => ({
  id: `${Date.now()}-${Math.random().toString(16).slice(2)}`,
  role,
  content
})

const STREAM_RENDER_INTERVAL = 24

const createStreamRenderer = (appendText) => {
  let queue = ''
  let timer = null
  let finishResolver = null

  const resolveIfIdle = () => {
    if (!queue && !timer && finishResolver) {
      finishResolver()
      finishResolver = null
    }
  }

  const takeRenderSize = () => {
    if (queue.length > 240) return 4
    if (queue.length > 80) return 2
    return 1
  }

  const renderNext = () => {
    if (!queue) {
      timer = null
      resolveIfIdle()
      return
    }

    const size = takeRenderSize()
    const text = queue.slice(0, size)
    queue = queue.slice(size)
    appendText(text)
    timer = window.setTimeout(renderNext, STREAM_RENDER_INTERVAL)
  }

  const start = () => {
    if (!timer) {
      timer = window.setTimeout(renderNext, STREAM_RENDER_INTERVAL)
    }
  }

  return {
    push(text) {
      if (!text) return
      queue += text
      start()
    },
    finish() {
      if (!queue && !timer) {
        return Promise.resolve()
      }
      return new Promise(resolve => {
        finishResolver = resolve
        start()
      })
    },
    stop() {
      if (timer) {
        window.clearTimeout(timer)
      }
      timer = null
      queue = ''
      resolveIfIdle()
    }
  }
}

const scrollToBottom = async () => {
  await nextTick()
  const list = messageListRef.value
  if (list) {
    list.scrollTop = list.scrollHeight
  }
}

const cloneMessages = (items) => {
  return Array.isArray(items) ? items.map(item => ({ ...item })) : []
}

const resetDraftState = () => {
  activeSessionId.value = createDraftSessionId()
  conversationId.value = null
  messages.value = []
  inputMessage.value = ''
  streamingMessageId.value = null
  activeAbortController.value = null
  activeStreamRenderer.value = null
}

const buildSessionTitle = () => {
  const firstQuestion = messages.value.find(message => message.role === 'user')?.content
  const title = firstQuestion || (conversationId.value ? `会话 #${conversationId.value}` : '新会话')
  return title.length > 22 ? `${title.slice(0, 22)}...` : title
}

const normalizeSession = (session) => ({
  id: session.id || (session.conversationId ? `conversation-${session.conversationId}` : createDraftSessionId()),
  conversationId: session.conversationId || null,
  title: session.title || '新会话',
  messages: cloneMessages(session.messages),
  updatedAt: Number(session.updatedAt) || Date.now()
})

const upsertCurrentSession = () => {
  if (!conversationId.value && messages.value.length === 0) {
    return
  }

  const previousId = activeSessionId.value
  const nextId = conversationId.value ? `conversation-${conversationId.value}` : previousId
  const record = {
    id: nextId,
    conversationId: conversationId.value,
    title: buildSessionTitle(),
    messages: cloneMessages(messages.value),
    updatedAt: Date.now()
  }

  const index = sessions.value.findIndex(session =>
    session.id === previousId || (record.conversationId && session.conversationId === record.conversationId)
  )
  if (index >= 0) {
    sessions.value.splice(index, 1, record)
  } else {
    sessions.value.unshift(record)
  }

  activeSessionId.value = nextId
  sessions.value = sessionList.value.slice(0, 30)
}

const isConversationMissingError = (error) => {
  return String(error?.message || '').includes('会话不存在')
}

const detachStaleConversation = (staleConversationId) => {
  if (!staleConversationId) return
  conversationId.value = null
  sessions.value = sessions.value.filter(session => session.conversationId !== staleConversationId)
  if (activeSessionId.value === `conversation-${staleConversationId}`) {
    activeSessionId.value = createDraftSessionId()
  }
}

const persistState = () => {
  upsertCurrentSession()
  localStorage.setItem(chatStateStorageKey, JSON.stringify({
    activeSessionId: activeSessionId.value,
    conversationId: conversationId.value,
    messages: messages.value,
    sessions: sessions.value
  }))
}

const readStoredState = () => {
  const currentState = localStorage.getItem(chatStateStorageKey)
  if (currentState) return { raw: currentState, fromLegacyStorage: false }

  const legacyState = sessionStorage.getItem(legacyChatStateStorageKey)
  return { raw: legacyState, fromLegacyStorage: Boolean(legacyState) }
}

const restoreState = () => {
  try {
    const { raw, fromLegacyStorage } = readStoredState()
    if (!raw) return
    const state = JSON.parse(raw)
    sessions.value = Array.isArray(state.sessions) ? state.sessions.map(normalizeSession) : []
    activeSessionId.value = state.activeSessionId || activeSessionId.value
    conversationId.value = state.conversationId || null
    messages.value = Array.isArray(state.messages) ? state.messages : []

    const activeSession = sessions.value.find(session => session.id === activeSessionId.value)
    if (activeSession && messages.value.length === 0 && !conversationId.value) {
      conversationId.value = activeSession.conversationId || null
      messages.value = cloneMessages(activeSession.messages)
    }

    if (messages.value.length > 0 || conversationId.value) {
      upsertCurrentSession()
    }
    if (fromLegacyStorage) {
      persistState()
      sessionStorage.removeItem(legacyChatStateStorageKey)
    }
  } catch (error) {
    localStorage.removeItem(chatStateStorageKey)
    sessionStorage.removeItem(legacyChatStateStorageKey)
  }
}

const usePrompt = (prompt) => {
  inputMessage.value = prompt.text || prompt
  sendMessage()
}

const sendMessage = async () => {
  const question = inputMessage.value.trim()
  if (!question || loading.value) return

  messages.value.push(buildMessage('user', question))
  const assistantMessage = buildMessage('assistant', '')
  messages.value.push(assistantMessage)
  const assistantMessageIndex = messages.value.length - 1
  streamingMessageId.value = assistantMessage.id
  inputMessage.value = ''
  loading.value = true
  await scrollToBottom()

  const appendAssistantContent = (content) => {
    const currentMessage = messages.value[assistantMessageIndex]
    if (!currentMessage) return
    currentMessage.content += content
  }

  const getAssistantContent = () => {
    return messages.value[assistantMessageIndex]?.content || ''
  }

  const setAssistantContent = (content) => {
    const currentMessage = messages.value[assistantMessageIndex]
    if (!currentMessage) return
    currentMessage.content = content
  }

  const streamRenderer = createStreamRenderer((content) => {
    appendAssistantContent(content)
    scrollToBottom()
  })
  const abortController = new AbortController()
  activeAbortController.value = abortController
  activeStreamRenderer.value = streamRenderer
  const streamHandlers = {
    signal: abortController.signal,
    onMeta: (data) => {
      conversationId.value = data?.conversationId || conversationId.value
    },
    onChunk: (content) => {
      streamRenderer.push(content)
    },
    onDone: (data) => {
      conversationId.value = data?.conversationId || conversationId.value
    }
  }
  const requestStream = (nextConversationId) => {
    return streamChatWithAgent({
      conversationId: nextConversationId,
      message: question
    }, streamHandlers)
  }

  try {
    await requestStream(conversationId.value)
    await streamRenderer.finish()
    if (!getAssistantContent()) {
      setAssistantContent('模型没有生成内容，请检查后端 Ollama 调用日志。')
    }
  } catch (error) {
    await streamRenderer.finish()
    if (error.__aborted) {
      const existingContent = getAssistantContent()
      setAssistantContent(existingContent || '已停止生成。')
    } else if (isConversationMissingError(error) && conversationId.value) {
      const staleConversationId = conversationId.value
      detachStaleConversation(staleConversationId)
      setAssistantContent('')
      try {
        await requestStream(null)
        await streamRenderer.finish()
        if (!getAssistantContent()) {
          setAssistantContent('模型没有生成内容，请检查后端 Ollama 调用日志。')
        }
      } catch (retryError) {
        await streamRenderer.finish()
        const existingContent = getAssistantContent()
        setAssistantContent(existingContent
          ? `${existingContent}\n\n（响应中断：${retryError.message || '请稍后再试'}）`
          : (retryError.message || '请求失败，请稍后再试。')
        )
      }
    } else {
      const existingContent = getAssistantContent()
      setAssistantContent(existingContent
        ? `${existingContent}\n\n（响应中断：${error.message || '请稍后再试'}）`
        : (error.message || '请求失败，请稍后再试。')
      )
    }
  } finally {
    streamingMessageId.value = null
    loading.value = false
    activeAbortController.value = null
    activeStreamRenderer.value = null
    persistState()
    await scrollToBottom()
  }
}

const stopGeneration = () => {
  if (!loading.value) return
  activeStreamRenderer.value?.stop()
  activeAbortController.value?.abort()
}

const regenerateLastResponse = async () => {
  if (loading.value) return
  const lastUserIndex = messages.value.map(message => message.role).lastIndexOf('user')
  if (lastUserIndex < 0) return
  const question = messages.value[lastUserIndex]?.content || ''
  if (!question.trim()) return
  messages.value = messages.value.slice(0, lastUserIndex)
  inputMessage.value = question
  await sendMessage()
}

const startNewChat = () => {
  if (loading.value) return
  upsertCurrentSession()
  resetDraftState()
  persistState()
}

const selectSession = async (session) => {
  if (loading.value) return
  upsertCurrentSession()
  activeSessionId.value = session.id
  conversationId.value = session.conversationId || null
  messages.value = cloneMessages(session.messages)
  inputMessage.value = ''
  persistState()
  await scrollToBottom()
}

const handleDeleteSession = async (session) => {
  if (!session || loading.value) return

  try {
    await ElMessageBox.confirm(
      `确定删除会话「${session.title || '未命名会话'}」吗？`,
      '删除会话',
      {
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonType: 'danger',
        type: 'warning'
      }
    )
  } catch (error) {
    return
  }

  try {
    if (session.conversationId) {
      await deleteAgentConversation(session.conversationId)
    }

    sessions.value = sessions.value.filter(item => {
      if (item.id === session.id) return false
      if (session.conversationId && item.conversationId === session.conversationId) return false
      return true
    })

    if (activeSessionId.value === session.id) {
      resetDraftState()
    }

    persistState()
    ElMessage.success('会话已删除')
  } catch (error) {
    ElMessage.error(error.message || '删除会话失败')
  }
}

const clearMessages = () => {
  if (loading.value) return
  messages.value = []
  persistState()
}

const triggerDocumentUpload = () => {
  if (!canUploadDocument.value || uploadingDocument.value) return
  uploadInputRef.value?.click()
}

const handleDocumentUpload = async (event) => {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || uploadingDocument.value) return

  uploadingDocument.value = true
  uploadHint.value = ''
  try {
    const result = await uploadAgentDocument({
      file
    })
    uploadHint.value = `${result.fileName || file.name} 已入库`
    ElMessage.success('知识库文档上传成功')
  } catch (error) {
    uploadHint.value = ''
  } finally {
    uploadingDocument.value = false
  }
}

const handlePaste = (event) => {
  const items = event.clipboardData?.items
  if (!items) return
  for (const item of items) {
    if (item.type.startsWith('image/')) {
      event.preventDefault()
      ElMessage.error({
        message: 'Cannot read "image.png" (this model does not support image input)',
        duration: 5000
      })
      return
    }
  }
}

const copyMessage = async (content) => {
  try {
    await navigator.clipboard.writeText(content)
    ElMessage.success('已复制')
  } catch (error) {
    ElMessage.warning('复制失败')
  }
}

const formatSessionTime = (value) => {
  if (!value) return '刚刚'
  const date = new Date(value)
  const now = new Date()
  const sameDay = date.toDateString() === now.toDateString()
  if (sameDay) {
    return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
  }
  return date.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}

watch([messages, conversationId], () => {
  if (!loading.value) {
    persistState()
  }
}, { deep: true })

onMounted(async () => {
  restoreState()
  await scrollToBottom()
})
</script>

<style scoped>
.chat-ai-page {
  height: 100%;
  min-height: 100%;
  width: 100%;
  display: flex;
  background: #fff;
  color: #1f2937;
  overflow: hidden;
}

.chat-ai-sidebar {
  width: 272px;
  flex: 0 0 272px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px 12px 12px;
  background: #fff;
  border-right: 1px solid #e5e7eb;
  overflow: hidden;
}

.sidebar-top {
  display: flex;
}

.new-chat-btn,
.clear-btn,
.copy-btn,
.upload-btn,
.session-item,
.session-delete,
.send-btn,
.stop-btn,
.regenerate-btn {
  border: 0;
  font: inherit;
  cursor: pointer;
}

.new-chat-btn {
  width: 100%;
  height: 40px;
  border-radius: 8px;
  background: #111827;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-weight: 600;
}

.new-chat-btn:hover {
  background: #1f2937;
}

.upload-panel,
.session-panel,
.history-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.panel-label {
  font-size: 13px;
  font-weight: 700;
  color: #6b7280;
}

.file-input {
  display: none;
}

.upload-btn {
  width: 100%;
  height: 38px;
  border-radius: 8px;
  background: #ecfdf5;
  color: #047857;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  font-weight: 600;
}

.upload-btn:hover:not(:disabled) {
  background: #d1fae5;
}

.upload-btn:disabled {
  cursor: not-allowed;
  opacity: .65;
}

.upload-hint {
  color: #059669;
  font-size: 12px;
  line-height: 1.45;
  word-break: break-word;
}

.session-id {
  min-height: 36px;
  border-radius: 8px;
  padding: 8px 10px;
  background: #f9fafb;
  color: #4b5563;
  font-family: Consolas, Monaco, monospace;
  font-size: 13px;
}

.session-empty {
  min-height: 36px;
  border-radius: 8px;
  padding: 9px 10px;
  background: #f9fafb;
  color: #9ca3af;
  font-size: 13px;
}

.history-panel {
  min-height: 0;
  flex: 1;
  overflow-y: auto;
  padding-right: 2px;
}

.session-item {
  width: 100%;
  min-height: 54px;
  border-radius: 8px;
  padding: 9px 10px;
  background: #f9fafb;
  color: #374151;
  text-align: left;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.session-content {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-delete {
  width: 28px;
  height: 28px;
  flex: 0 0 28px;
  border-radius: 6px;
  background: transparent;
  color: #9ca3af;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.session-delete:hover:not(:disabled) {
  background: #fef2f2;
  color: #ef4444;
}

.session-delete:disabled {
  cursor: not-allowed;
  opacity: .55;
}

.session-item:hover {
  background: #eef6ff;
  color: #1677ff;
}

.session-item.active {
  background: #e8f3ff;
  color: #0f5fc6;
}

.session-title {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
  font-weight: 600;
}

.session-meta {
  color: #8b949e;
  font-size: 12px;
}

.chat-ai-main {
  min-width: 0;
  min-height: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  background: #fff;
  overflow: hidden;
}

.chat-header {
  height: 64px;
  flex: 0 0 64px;
  padding: 0 24px;
  border-bottom: 1px solid #ececf1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.chat-header h1 {
  margin: 0;
  font-size: 20px;
  line-height: 1.2;
  letter-spacing: 0;
}

.chat-header p {
  margin: 6px 0 0;
  color: #6b7280;
  font-size: 13px;
}

.clear-btn {
  height: 34px;
  padding: 0 12px;
  border-radius: 7px;
  background: #f3f4f6;
  color: #4b5563;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.clear-btn:hover:not(:disabled) {
  color: #ef4444;
  background: #fef2f2;
}

.clear-btn:disabled {
  cursor: not-allowed;
  opacity: .55;
}

.message-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 0 28px;
  width: 100%;
}

.empty-state {
  min-height: 100%;
  max-width: 860px;
  width: 100%;
  margin: 0 auto;
  padding: 56px 24px 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.empty-icon {
  width: 56px;
  height: 56px;
  border-radius: 16px;
  background: #111827;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
}

.empty-state h2 {
  margin: 18px 0 8px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 0;
}

.empty-helper {
  margin-bottom: 22px;
  color: #6b7280;
  font-size: 14px;
  max-width: 640px;
  line-height: 1.7;
}

.empty-prompts {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.empty-prompts button {
  min-height: 86px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  color: #374151;
  padding: 14px;
  text-align: left;
  cursor: pointer;
  font: inherit;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  transition: border-color .18s ease, background .18s ease, box-shadow .18s ease, transform .18s ease;
}

.empty-prompts button:hover {
  border-color: #91caff;
  background: #f8fbff;
  color: #1677ff;
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgba(15, 23, 42, .08);
}

.empty-prompts button.alert {
  border-color: #fed7aa;
  background: #fff7ed;
}

.empty-prompts button.alert:hover {
  border-color: #fb923c;
  color: #c2410c;
}

.prompt-icon {
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 8px;
  background: #eef6ff;
  color: #1677ff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.empty-prompts button.alert .prompt-icon {
  background: #ffedd5;
  color: #ea580c;
}

.prompt-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.prompt-copy strong {
  font-size: 14px;
  line-height: 1.2;
  color: #111827;
}

.prompt-copy span {
  color: #4b5563;
  font-size: 13px;
  line-height: 1.5;
}

.message-row {
  width: 100%;
  max-width: none;
  margin: 0;
  padding: 14px 24px;
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.message-user {
  flex-direction: row-reverse;
}

.avatar {
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
}

.avatar.user {
  background: #1677ff;
  color: #fff;
}

.avatar.assistant {
  background: #111827;
  color: #fff;
}

.message-body {
  min-width: 0;
  max-width: calc(100% - 48px);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.message-user .message-body {
  align-items: flex-end;
}

.message-meta {
  color: #8b949e;
  font-size: 12px;
}

.message-bubble {
  max-width: 100%;
  min-height: 24px;
  border-radius: 12px;
  padding: 12px 14px;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 14px;
}

.message-user .message-bubble {
  background: #1677ff;
  color: #fff;
  border-top-right-radius: 4px;
}

.message-assistant .message-bubble {
  background: #f6f7f9;
  color: #1f2937;
  border-top-left-radius: 4px;
}

.copy-btn {
  width: fit-content;
  height: 26px;
  border-radius: 6px;
  background: transparent;
  color: #8b949e;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
}

.copy-btn:hover {
  background: #f3f4f6;
  color: #1677ff;
}

.thinking {
  min-width: 76px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.thinking span {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #9ca3af;
  animation: thinking 1s ease-in-out infinite;
}

.thinking span:nth-child(2) {
  animation-delay: .14s;
}

.thinking span:nth-child(3) {
  animation-delay: .28s;
}

@keyframes thinking {

  0%,
  80%,
  100% {
    transform: translateY(0);
    opacity: .45;
  }

  40% {
    transform: translateY(-4px);
    opacity: 1;
  }
}

.composer-wrap {
  flex: 0 0 auto;
  padding: 10px 32px 24px;
  background: #fff;
  border-top: 1px solid #f0f0f0;
  width: 100%;
}

.composer-toolbar {
  min-height: 26px;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: #8b949e;
  font-size: 12px;
}

.regenerate-btn {
  height: 26px;
  padding: 0 8px;
  border-radius: 6px;
  background: transparent;
  color: #4b5563;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
}

.regenerate-btn:hover {
  background: #f3f4f6;
  color: #1677ff;
}

.composer {
  width: 100%;
  max-width: none;
  margin: 0;
  border: 1px solid #d9dfe7;
  border-radius: 12px;
  padding: 8px 8px 8px 14px;
  background: #fff;
  display: flex;
  align-items: center;
  gap: 8px;
  box-shadow: 0 10px 28px rgba(15, 23, 42, .08);
  transition: border-color .2s ease, box-shadow .2s ease, transform .2s ease;
  will-change: transform;
}

.composer:focus-within {
  border-color: #91caff;
  transform: translateY(-5px);
  box-shadow: 0 18px 38px rgba(15, 23, 42, .14);
  animation: composer-float-up .22s cubic-bezier(.2, .8, .2, 1);
}

.composer :deep(.el-textarea__inner) {
  padding: 6px 0;
  border: 0;
  box-shadow: none;
  font-size: 15px;
  line-height: 1.6;
}

.composer-hint {
  margin-top: 4px;
  padding-left: 2px;
  font-size: 11px;
  color: #b0b4ba;
  user-select: none;
  line-height: 1.3;
}

.send-btn {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 9px;
  background: #e5e7eb;
  color: #9ca3af;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  transition: background .18s ease, color .18s ease, transform .18s ease;
}

.send-btn.ready {
  background: #0f3f8f;
  color: #fff;
}

.send-btn:hover:not(:disabled) {
  background: #1677ff;
  transform: translateY(-1px);
}

.send-btn:disabled {
  cursor: not-allowed;
  background: #e5e7eb;
  color: #9ca3af;
}

.stop-btn {
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border-radius: 9px;
  background: #fee2e2;
  color: #dc2626;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.stop-btn:hover {
  background: #fecaca;
}

@keyframes composer-float-up {
  from {
    transform: translateY(0);
  }

  to {
    transform: translateY(-5px);
  }
}

@media (max-width: 900px) {
  .chat-ai-sidebar {
    display: none;
  }

  .chat-header {
    padding: 0 18px;
  }

  .message-row {
    padding: 14px 16px;
  }

  .empty-prompts {
    grid-template-columns: 1fr;
  }

  .composer-wrap {
    padding: 12px 14px 22px;
  }

  .composer-toolbar {
    align-items: flex-start;
    flex-direction: column;
  }

}
</style>

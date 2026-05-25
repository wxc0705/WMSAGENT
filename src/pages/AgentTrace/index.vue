<template>
  <div class="trace-page">
    <section class="toolbar">
      <div class="title-block">
        <h2>Agent Trace</h2>
        <p>查看每次 Agent 执行的路由、ReAct 轮次、工具参数、SQL 和最终回答。</p>
      </div>
      <div class="filters">
        <el-input
          v-model="query.keyword"
          class="keyword-input"
          clearable
          placeholder="搜索问题 / 回答 / 错误"
          @keyup.enter="loadTraces"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <el-select v-model="query.route" clearable placeholder="路由" class="route-select">
          <el-option label="普通对话" value="general_chat" />
          <el-option label="数据查询" value="business_sql" />
          <el-option label="流程规则" value="rag_chat" />
          <el-option label="分析建议" value="analysis_advice" />
        </el-select>
        <el-select v-model="query.success" clearable placeholder="状态" class="status-select">
          <el-option label="成功" :value="true" />
          <el-option label="失败" :value="false" />
        </el-select>
        <el-button type="primary" :icon="Refresh" :loading="loading" @click="loadTraces">刷新</el-button>
      </div>
    </section>

    <section class="content">
      <el-table
        v-loading="loading"
        :data="pagedTraces"
        height="calc(100vh - 292px)"
        row-key="id"
        border
        @row-click="openDetail"
      >
        <el-table-column prop="id" label="Trace ID" width="96" />
        <el-table-column prop="route" label="路由" width="128">
          <template #default="{ row }">
            <el-tag :type="routeTagType(row.route)" effect="plain">{{ routeLabel(row.route) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="success" label="状态" width="92">
          <template #default="{ row }">
            <el-tag :type="row.success ? 'success' : 'danger'" effect="plain">
              {{ row.success ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="originalQuestion" label="用户问题" min-width="260" show-overflow-tooltip />
        <el-table-column prop="correctedQuestion" label="纠错后问题" min-width="220" show-overflow-tooltip />
        <el-table-column prop="intent" label="Intent" width="150" show-overflow-tooltip />
        <el-table-column prop="durationMs" label="耗时" width="100">
          <template #default="{ row }">{{ row.durationMs || 0 }} ms</template>
        </el-table-column>
        <el-table-column prop="modelName" label="模型" width="150" show-overflow-tooltip />
        <el-table-column prop="createTime" label="时间" width="150" />
        <el-table-column label="操作" width="92" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-container" v-if="sortedTraces.length > 0">
        <el-pagination
          v-model:current-page="pagination.currentPage"
          v-model:page-size="pagination.pageSize"
          :page-sizes="[10, 15, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          :total="sortedTraces.length"
          background
        />
      </div>
    </section>

    <ExportButton
      type="agentTrace"
      filename="Agent Trace.xls"
      :get-params="buildExportParams"
    />

    <Teleport to="body">
      <Transition name="trace-drawer">
        <div v-if="detailVisible" class="trace-drawer-mask" @click.self="detailVisible = false">
          <aside class="trace-drawer" role="dialog" aria-modal="true" aria-label="Agent 执行详情">
            <div class="drawer-shell">
              <header class="drawer-head">
                <div>
                  <div class="drawer-title-row">
                    <h3>Agent 执行详情</h3>
                    <el-tag v-if="detail.trace" :type="detail.trace.success ? 'success' : 'danger'" effect="light">
                      {{ detail.trace.success ? '成功' : '失败' }}
                    </el-tag>
                  </div>
                  <p v-if="detail.trace">Trace #{{ detail.trace.id }} · {{ routeLabel(detail.trace.route) }}</p>
                  <p v-else>正在读取执行链路</p>
                </div>
                <el-button circle plain :icon="Close" @click="detailVisible = false" />
              </header>

              <div v-if="detailLoading && !detail.trace" class="drawer-loading">
                <el-skeleton :rows="8" animated />
              </div>

              <div v-else-if="detail.trace" class="detail-body">
                <section class="trace-summary-grid">
                  <div class="summary-item">
                    <span>路由</span>
                    <strong>{{ routeLabel(detail.trace.route) }}</strong>
                  </div>
                  <div class="summary-item">
                    <span>模型</span>
                    <strong>{{ detail.trace.modelName || '-' }}</strong>
                  </div>
                  <div class="summary-item">
                    <span>耗时</span>
                    <strong>{{ detail.trace.durationMs || 0 }} ms</strong>
                  </div>
                  <div class="summary-item">
                    <span>步骤</span>
                    <strong>{{ detail.steps.length }}</strong>
                  </div>
                </section>

                <section class="detail-section">
                  <div class="section-head">基础信息</div>
                  <el-descriptions :column="2" border>
                    <el-descriptions-item label="用户">{{ detail.trace.userId }}</el-descriptions-item>
                    <el-descriptions-item label="角色">{{ detail.trace.role || '-' }}</el-descriptions-item>
                    <el-descriptions-item label="Intent">{{ detail.trace.intent || '-' }}</el-descriptions-item>
                    <el-descriptions-item label="创建时间">{{ detail.trace.createTime || '-' }}</el-descriptions-item>
                    <el-descriptions-item label="原始问题" :span="2">{{ detail.trace.originalQuestion || '-' }}</el-descriptions-item>
                    <el-descriptions-item label="纠错后问题" :span="2">{{ detail.trace.correctedQuestion || '-' }}</el-descriptions-item>
                  </el-descriptions>
                </section>

                <section class="detail-section">
                  <div class="section-head">最终回答</div>
                  <pre class="answer-pre">{{ detail.trace.answer || '-' }}</pre>
                </section>

                <section v-if="detail.trace.errorMessage" class="detail-section error-section">
                  <div class="section-head">错误信息</div>
                  <pre class="error-pre">{{ detail.trace.errorMessage }}</pre>
                </section>

                <section class="detail-section">
                  <div class="section-head">执行步骤</div>
                  <el-empty v-if="!detail.steps.length" description="暂无执行步骤" :image-size="76" />
                  <el-timeline v-else class="step-timeline">
                    <el-timeline-item
                      v-for="step in detail.steps"
                      :key="step.id"
                      :timestamp="step.createTime"
                      :type="step.success ? 'primary' : 'danger'"
                      placement="top"
                    >
                      <div class="step-panel">
                        <div class="step-head">
                          <span class="step-title">#{{ step.stepNo }} {{ stepTypeLabel(step.stepType) }}</span>
                          <span class="step-meta">{{ step.durationMs || 0 }} ms</span>
                        </div>
                        <div class="step-tags">
                          <el-tag v-if="step.actionType" size="small" effect="plain">{{ step.actionType }}</el-tag>
                          <el-tag v-if="step.actionName" size="small" type="success" effect="plain">{{ step.actionName }}</el-tag>
                          <el-tag v-if="step.rowCount !== null && step.rowCount !== undefined" size="small" type="info" effect="plain">
                            {{ step.rowCount }} 行
                          </el-tag>
                          <el-tag v-if="step.repeatCount > 1" size="small" type="warning" effect="plain">
                            重复第 {{ step.repeatCount }} 次
                          </el-tag>
                        </div>
                        <div v-if="step.displaySummary" class="step-summary">
                          {{ step.displaySummary }}
                        </div>
                        <el-collapse>
                          <el-collapse-item v-if="step.thought" title="Thought">
                            <pre>{{ step.thought }}</pre>
                          </el-collapse-item>
                          <el-collapse-item v-if="step.actionArguments" title="Action 参数">
                            <pre>{{ prettyJson(step.actionArguments) }}</pre>
                          </el-collapse-item>
                          <el-collapse-item v-if="step.observation" title="Observation">
                            <pre>{{ step.observation }}</pre>
                          </el-collapse-item>
                          <el-collapse-item v-if="step.sqlText" title="SQL">
                            <pre>{{ step.sqlText }}</pre>
                          </el-collapse-item>
                          <el-collapse-item v-if="step.dataJson" title="Data">
                            <pre>{{ prettyJson(step.dataJson) }}</pre>
                          </el-collapse-item>
                          <el-collapse-item v-if="step.errorMessage" title="Error">
                            <pre class="error-pre">{{ step.errorMessage }}</pre>
                          </el-collapse-item>
                        </el-collapse>
                      </div>
                    </el-timeline-item>
                  </el-timeline>
                </section>
              </div>
            </div>
          </aside>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Close, Refresh, Search } from '@element-plus/icons-vue'
import ExportButton from '../../components/ExportButton.vue'
import { fetchAgentTraceDetail, fetchAgentTraces } from '../../api/agent.js'

const loading = ref(false)
const detailLoading = ref(false)
const detailVisible = ref(false)
const traces = ref([])
const detail = reactive({
  trace: null,
  steps: []
})

const query = reactive({
  keyword: '',
  route: '',
  success: null,
  limit: 300
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 15
})

const sortedTraces = computed(() => {
  return [...traces.value].sort((left, right) => Number(left.id || 0) - Number(right.id || 0))
})

const pagedTraces = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return sortedTraces.value.slice(start, start + pagination.pageSize)
})

const buildExportParams = () => ({
  keyword: query.keyword || undefined,
  route: query.route || undefined,
  success: query.success === null ? undefined : query.success,
  limit: query.limit
})

const loadTraces = async () => {
  loading.value = true
  try {
    traces.value = await fetchAgentTraces(buildExportParams())
    pagination.currentPage = 1
  } catch (error) {
    ElMessage.error(error.message || 'Trace 加载失败')
  } finally {
    loading.value = false
  }
}

const openDetail = async (row) => {
  if (!row?.id || detailLoading.value) return
  detailLoading.value = true
  detailVisible.value = true
  try {
    const data = await fetchAgentTraceDetail(row.id)
    detail.trace = data.trace || null
    detail.steps = normalizeTraceSteps(data.steps || [])
  } catch (error) {
    ElMessage.error(error.message || 'Trace 详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

const routeLabel = (route) => {
  const labels = {
    general_chat: '普通对话',
    business_sql: '数据查询',
    rag_chat: '流程规则',
    analysis_advice: '分析建议'
  }
  return labels[route] || route || '-'
}

const routeTagType = (route) => {
  const types = {
    general_chat: 'info',
    business_sql: 'success',
    rag_chat: 'warning',
    analysis_advice: 'primary'
  }
  return types[route] || 'info'
}

const stepTypeLabel = (type) => {
  const labels = {
    question_correction: '问题纠错',
    route_decision: '任务路由',
    query_rewrite: '问题重写',
    rag_retrieve: 'RAG 检索',
    rag_llm_answer: 'RAG 回答',
    general_llm_answer: '普通 LLM',
    react_round: 'ReAct 轮次',
    react_tool: '工具调用',
    react_sql: 'SQL 查询',
    react_final: '最终回答',
    react_max_round_final: '轮次上限总结',
    error: '异常'
  }
  return labels[type] || type || '步骤'
}

const prettyJson = (value) => {
  if (!value) return ''
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch (error) {
    return value
  }
}

const normalizeTraceSteps = (steps) => {
  const seen = new Map()
  return steps.map((step) => {
    const displaySummary = summarizeStep(step)
    const key = `${step.stepType || ''}|${step.actionType || ''}|${displaySummary || compactText(step.errorMessage || step.observation || '', 180)}`
    const repeatCount = (seen.get(key) || 0) + 1
    seen.set(key, repeatCount)
    return {
      ...step,
      displaySummary,
      repeatCount
    }
  })
}

const summarizeStep = (step) => {
  const schemaText = [step.errorMessage, step.observation, step.actionArguments]
    .filter(Boolean)
    .find(text => String(text).includes('SQL_SCHEMA_VALIDATION_FAILED'))
  if (schemaText) {
    return summarizeSchemaValidation(schemaText)
  }

  const repairText = [step.errorMessage, step.observation, step.actionArguments]
    .filter(Boolean)
    .find(text => String(text).includes('SQL_REPAIR'))
  if (repairText) {
    return summarizeRepairFailure(repairText)
  }

  if (step.actionType === 'SQL_VALIDATE' && step.success === false) {
    return compactText(step.errorMessage || step.observation || 'SQL 校验失败', 220)
  }
  if (step.actionType === 'SQL_REPAIR') {
    return compactText(step.observation || step.thought || '生成 SQL 修复计划', 220)
  }
  if (step.actionType === 'SQL_EXECUTE') {
    return `SQL 执行完成，返回 ${step.rowCount ?? 0} 行。`
  }
  return ''
}

const summarizeSchemaValidation = (text) => {
  const payload = parseFirstJsonObject(text)
  const errors = Array.isArray(payload?.errors) ? payload.errors : []
  if (!errors.length) {
    return compactText(text, 260)
  }
  const first = errors[0]
  const reference = first.reference || [first.owner, first.column].filter(Boolean).join('.')
  const table = first.table || first.owner || '-'
  const missingColumn = first.missingColumn || first.column || '-'
  const preferred = Array.isArray(first.preferredCandidateColumns)
    ? first.preferredCandidateColumns.slice(0, 3).join('、')
    : ''
  const joinHint = Array.isArray(first.joinHints) && first.joinHints.length
    ? `；建议 JOIN：${first.joinHints.slice(0, 2).join('；')}`
    : ''
  const candidate = preferred ? `；可改用：${preferred}` : ''
  return `字段归属校验失败：${reference || missingColumn} 不属于 ${table}，缺失字段 ${missingColumn}${candidate}${joinHint}`
}

const summarizeRepairFailure = (text) => {
  const payload = parseFirstJsonObject(text)
  if (!payload) return compactText(text, 240)
  if (payload.repeatedForbiddenPattern) {
    return `修复反思未生效：SQL 仍然重复使用 ${payload.repeatedForbiddenPattern}。`
  }
  if (payload.repeatedBadColumnOutsideJoin) {
    return `修复计划未生效：字段 ${payload.repeatedBadColumnOutsideJoin} 仍出现在非 JOIN 位置。`
  }
  if (payload.missingRequiredTable) {
    return `修复计划未生效：缺少必须 JOIN 的表 ${payload.missingRequiredTable}。`
  }
  return compactText(text, 240)
}

const parseFirstJsonObject = (value) => {
  const text = String(value || '')
  const start = text.indexOf('{')
  if (start < 0) return null
  let depth = 0
  let inString = false
  let escaped = false
  for (let index = start; index < text.length; index += 1) {
    const char = text[index]
    if (escaped) {
      escaped = false
      continue
    }
    if (char === '\\') {
      escaped = true
      continue
    }
    if (char === '"') {
      inString = !inString
      continue
    }
    if (inString) continue
    if (char === '{') depth += 1
    if (char === '}') {
      depth -= 1
      if (depth === 0) {
        try {
          return JSON.parse(text.slice(start, index + 1))
        } catch (error) {
          return null
        }
      }
    }
  }
  return null
}

const compactText = (value, maxLength = 220) => {
  const text = String(value || '').replace(/\s+/g, ' ').trim()
  return text.length > maxLength ? `${text.slice(0, maxLength)}...` : text
}

watch(
  () => [query.keyword, query.route, query.success],
  () => {
    pagination.currentPage = 1
  }
)

onMounted(loadTraces)
</script>

<style scoped>
.trace-page {
  min-height: 100%;
  background: #f2f3f5;
  padding: 24px;
}

.toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 16px;
  padding: 16px 18px;
  border: 1px solid #e5e6eb;
  border-bottom: 3px solid #1677ff;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 8px 20px rgba(15, 23, 42, .04);
}

.title-block h2 {
  margin: 0;
  font-size: 26px;
  color: #1f2937;
}

.title-block p {
  margin: 8px 0 0;
  color: #86909c;
  font-size: 14px;
}

.filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.keyword-input {
  width: 260px;
}

.route-select {
  width: 138px;
}

.status-select {
  width: 112px;
}

.content {
  background: #fff;
  border: 1px solid #e5e6eb;
  border-radius: 8px;
  padding: 12px;
}

.pagination-container {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
}

.trace-drawer-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  justify-content: flex-end;
  background: rgba(15, 23, 42, .28);
}

.trace-drawer {
  width: min(860px, 92vw);
  height: 100%;
  overflow-y: auto;
  background: #f5f7fa;
  box-shadow: -18px 0 40px rgba(15, 23, 42, .18);
}

.drawer-shell {
  min-height: 100%;
  background: #f5f7fa;
}

.drawer-head {
  position: sticky;
  top: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 18px 20px;
  border-bottom: 1px solid #e5e6eb;
  background: rgba(255, 255, 255, .96);
  backdrop-filter: blur(8px);
}

.drawer-title-row {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.drawer-title-row h3 {
  margin: 0;
  color: #111827;
  font-size: 18px;
}

.drawer-head p {
  margin: 6px 0 0;
  color: #86909c;
  font-size: 13px;
}

.detail-body {
  display: grid;
  gap: 14px;
  padding: 16px 18px 24px;
}

.drawer-loading {
  padding: 18px;
}

.trace-summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.summary-item,
.detail-section,
.step-panel {
  border: 1px solid #e5e6eb;
  border-radius: 8px;
  background: #fff;
}

.summary-item {
  min-width: 0;
  padding: 12px;
}

.summary-item span {
  display: block;
  color: #86909c;
  font-size: 12px;
}

.summary-item strong {
  display: block;
  margin-top: 6px;
  color: #1677ff;
  font-size: 16px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-section {
  padding: 14px;
}

.section-head {
  margin-bottom: 12px;
  color: #111827;
  font-size: 15px;
  font-weight: 700;
}

.answer-pre,
.error-pre,
.step-panel pre {
  margin: 0;
  max-height: 360px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: Consolas, "Microsoft YaHei", monospace;
  font-size: 13px;
  line-height: 1.65;
}

.answer-pre,
.step-panel pre {
  color: #1f2937;
}

.error-pre {
  color: #f56c6c;
}

.error-section {
  border-color: #ffd8d8;
  background: #fff7f7;
}

.step-timeline {
  margin-top: 4px;
}

.step-panel {
  padding: 12px;
}

.step-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.step-title {
  font-weight: 700;
  color: #1f2937;
}

.step-meta {
  color: #86909c;
  font-size: 12px;
}

.step-tags {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}

.step-summary {
  margin-bottom: 10px;
  padding: 9px 10px;
  border: 1px solid #e8eef8;
  border-radius: 6px;
  background: #f7faff;
  color: #1f2937;
  font-size: 13px;
  line-height: 1.55;
}

:deep(.detail-section .el-descriptions__label) {
  width: 104px;
  color: #6b7280;
}

:deep(.step-panel .el-collapse) {
  border-top: 1px solid #edf0f5;
  border-bottom: 0;
}

:deep(.step-panel .el-collapse-item__wrap) {
  border-bottom: 0;
}

.trace-drawer-enter-active,
.trace-drawer-leave-active {
  transition: opacity .18s ease;
}

.trace-drawer-enter-active .trace-drawer,
.trace-drawer-leave-active .trace-drawer {
  transition: transform .22s ease;
}

.trace-drawer-enter-from,
.trace-drawer-leave-to {
  opacity: 0;
}

.trace-drawer-enter-from .trace-drawer,
.trace-drawer-leave-to .trace-drawer {
  transform: translateX(100%);
}

@media (max-width: 960px) {
  .toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .filters {
    justify-content: flex-start;
  }

  .keyword-input,
  .route-select,
  .status-select {
    width: 100%;
  }

  .trace-summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .trace-summary-grid {
    grid-template-columns: 1fr;
  }
}
</style>

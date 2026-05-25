<template>
  <div class="dashboard-page page-container">
    <div class="page-head">
      <div>
        <h2>{{ profile.title || '业务仪表盘' }}</h2>
        <p>{{ profile.description || '采购、销售、仓储和库存业务总览' }}</p>
      </div>
      <el-button type="primary" :loading="loading" @click="loadData">刷新</el-button>
    </div>

    <div v-for="(group, groupIndex) in metricGroups" :key="groupIndex" class="metric-grid">
      <div
        v-for="card in group"
        :key="card.label"
        class="metric-card"
        :class="[card.tone, { clickable: card.route }]"
        @click="goToCard(card)"
      >
        <span>{{ card.label }}</span>
        <strong :class="card.tone">{{ formatCardValue(card) }}</strong>
        <small>{{ card.subLabel }}</small>
      </div>
    </div>

    <div class="amount-grid" v-if="amountCards.length">
      <div
        v-for="card in amountCards"
        :key="card.label"
        class="amount-card"
        :class="{ clickable: card.route }"
        @click="goToCard(card)"
      >
        <span>{{ card.label }}</span>
        <strong>{{ formatCardValue(card) }}</strong>
        <small v-if="card.subLabel">{{ card.subLabel }}</small>
      </div>
    </div>

    <AiInsightCard
      title="AI 异常提醒"
      description="聚合低库存、锁定库存、出库缺口和调拨待办"
      :data="dashboardAi"
      :loading="dashboardAiLoading"
      :error="dashboardAiError"
      :cache-label="dashboardAiCacheLabel"
      table-title="异常提醒"
      advice-title="异常建议"
      primary-source="alerts"
      @refresh="refreshDashboardAi"
    />

    <div class="panel-grid">
      <el-card shadow="never" class="panel-card">
        <template #header>近 7 天出入库趋势</template>
        <div ref="flowChart" class="chart-box"></div>
      </el-card>
      <el-card shadow="never" class="panel-card">
        <template #header>仓库库存分布</template>
        <div ref="warehouseChart" class="chart-box"></div>
      </el-card>
    </div>

    <div class="table-grid">
      <el-card shadow="never" class="panel-card notification-card">
        <template #header>
          <div class="panel-header">
            <span>消息通知</span>
            <div class="panel-actions">
              <el-tag v-if="unreadCount > 0" type="warning" effect="plain">{{ unreadCount }} 条未读</el-tag>
              <el-button link type="primary" :loading="notificationLoading" @click="loadNotifications">刷新</el-button>
              <el-button link type="primary" :disabled="unreadCount === 0" @click="handleMarkAllRead">全部已读</el-button>
            </div>
          </div>
        </template>
        <el-empty v-if="!notificationLoading && notificationItems.length === 0" description="暂无通知" :image-size="86" />
        <div v-else class="dashboard-notification-list">
          <button
            v-for="item in notificationItems"
            :key="notificationKey(item)"
            class="dashboard-notification-item"
            :class="{ unread: !isReadNotification(item) }"
            type="button"
            @click="openNotification(item)"
          >
            <span class="notice-dot"></span>
            <span class="notice-main">
              <strong>{{ item.title || '业务通知' }}</strong>
              <small>{{ item.content || '' }}</small>
            </span>
            <span class="notice-meta">
              <em>{{ item.createTime || item.createdAt || '' }}</em>
              <el-tag size="small" :type="isReadNotification(item) ? 'info' : 'warning'" effect="plain">
                {{ isReadNotification(item) ? '已读' : '未读' }}
              </el-tag>
            </span>
          </button>
        </div>
      </el-card>

      <el-card shadow="never" class="panel-card">
        <template #header>待办事项</template>
        <el-table :data="todo" border stripe class="todo-table" @row-click="handleTodoClick">
          <el-table-column prop="type" label="类型" width="100" />
          <el-table-column prop="bizNo" label="单号" min-width="150" show-overflow-tooltip />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" type="warning">{{ statusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <el-card shadow="never" class="panel-card">
      <template #header>最近库存流水</template>
      <div v-if="recentFlows.length" ref="recentFlowChart" class="recent-flow-chart"></div>
      <el-empty v-else description="暂无库存流水" :image-size="90" />
    </el-card>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import echarts from '../../utils/echarts.js'
import { getDashboardData } from '../../api/dashboard.js'
import { getRecentNotifications, markAllNotificationsRead, markNotificationRead } from '../../api/notification.js'
import { getDashboardAiAlerts } from '../../api/agent.js'
import AiInsightCard from '../../components/AiInsightCard.vue'
import { useAiAnalysis } from '../../hooks/useAiAnalysis.js'

const router = useRouter()
const loading = ref(false)
const dashboardRole = ref('')
const profile = ref({})
const summary = ref({})
const metricGroups = ref([])
const amountCards = ref([])
const todo = ref([])
const flowTrend = ref([])
const warehouseStock = ref([])
const recentFlows = ref([])
const notificationItems = ref([])
const notificationLoading = ref(false)
const flowChart = ref(null)
const warehouseChart = ref(null)
const recentFlowChart = ref(null)
let flowChartInstance = null
let warehouseChartInstance = null
let recentFlowChartInstance = null
let isAlive = true

const DASHBOARD_AI_CACHE_KEY = 'wms:dashboard:ai-alerts:v2'
const {
  data: dashboardAi,
  loading: dashboardAiLoading,
  error: dashboardAiError,
  cacheLabel: dashboardAiCacheLabel,
  load: loadDashboardAi,
  refresh: refreshDashboardAi
} = useAiAnalysis(DASHBOARD_AI_CACHE_KEY, getDashboardAiAlerts, 'AI 异常提醒失败', {
  enabled: () => Boolean(localStorage.getItem('token')),
  acceptResult: () => isAlive && Boolean(localStorage.getItem('token'))
})

const toNumber = (value) => {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

const formatCurrency = (value) => new Intl.NumberFormat('zh-CN', {
  style: 'currency',
  currency: 'CNY',
  minimumFractionDigits: 2
}).format(toNumber(value))

const statusText = (status) => {
  const map = {
    PENDING: '待审核',
    NEW: '新建',
    APPROVED: '已审核',
    PROCESSING: '处理中'
  }
  return map[status] || status || '-'
}

const unreadCount = computed(() => toNumber(summary.value.unreadNotificationCount))

const formatCardValue = (card) => {
  if (card?.format === 'currency') {
    return formatCurrency(card.value)
  }
  return card?.value ?? 0
}

const normalizeRowNumbers = (rows, keys) => {
  return (rows || []).map((row) => {
    const next = { ...row }
    keys.forEach((key) => {
      next[key] = toNumber(next[key])
    })
    return next
  })
}

const goTo = (path) => {
  router.push(path)
}

const goToCard = (card) => {
  if (card?.route) {
    goTo(card.route)
  }
}

const handleTodoClick = (row) => {
  if (row?.route) {
    goTo(row.route)
  }
}

const isPersistentNotification = (item) => {
  const id = Number(item?.id)
  return Number.isInteger(id) && id > 0
}

const isReadNotification = (item) => Number(item?.isRead ?? 0) === 1

const notificationKey = (item) => {
  return item?.id || item?.messageKey || `${item?.title || 'notice'}-${item?.createTime || item?.createdAt || ''}`
}

const normalizeNotification = (item) => ({
  ...item,
  isRead: Number(item?.isRead ?? 0)
})

const setUnreadCount = (count) => {
  const value = Math.max(0, toNumber(count))
  summary.value = { ...summary.value, unreadNotificationCount: value }
  metricGroups.value = metricGroups.value.map(group =>
    group.map(card => card.label === '未读通知' ? { ...card, value } : card)
  )
}

const loadNotifications = async () => {
  if (!localStorage.getItem('token')) return
  notificationLoading.value = true
  try {
    notificationItems.value = (await getRecentNotifications(30)).map(normalizeNotification)
  } catch (error) {
    if (!error?.__aborted) {
      ElMessage.error('获取通知失败')
    }
  } finally {
    notificationLoading.value = false
  }
}

const openNotification = async (item) => {
  if (!isReadNotification(item) && isPersistentNotification(item)) {
    try {
      await markNotificationRead(item.id)
      notificationItems.value = notificationItems.value.map(current =>
        notificationKey(current) === notificationKey(item) ? { ...current, isRead: 1 } : current
      )
      setUnreadCount(unreadCount.value - 1)
    } catch (error) {
      ElMessage.error('标记通知失败')
    }
  }
  if (item?.route) {
    goTo(item.route)
  }
}

const handleMarkAllRead = async () => {
  if (unreadCount.value === 0) return
  try {
    await markAllNotificationsRead()
    notificationItems.value = notificationItems.value.map(item => ({ ...item, isRead: 1 }))
    setUnreadCount(0)
  } catch (error) {
    ElMessage.error('标记全部已读失败')
  }
}

const handleNotificationUpdated = () => {
  loadNotifications()
  loadData()
}

const renderFlowChart = () => {
  if (!flowChart.value) return
  if (!flowChartInstance) flowChartInstance = echarts.init(flowChart.value)
  flowChartInstance.setOption({
    color: ['#1677ff', '#52c41a'],
    tooltip: { trigger: 'axis', axisPointer: { type: 'line' } },
    legend: { data: ['入库', '出库'], bottom: 0 },
    grid: { left: '3%', right: '4%', top: 32, bottom: '16%', containLabel: true },
    xAxis: { type: 'category', data: flowTrend.value.map(item => item.date) },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { type: 'dashed', color: '#eee' } } },
    series: [
      {
        name: '入库',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 7,
        lineStyle: { width: 3 },
        areaStyle: { opacity: 0.08 },
        data: flowTrend.value.map(item => item.inbound)
      },
      {
        name: '出库',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 7,
        lineStyle: { width: 3 },
        areaStyle: { opacity: 0.08 },
        data: flowTrend.value.map(item => item.outbound)
      }
    ]
  }, true)
}

const renderWarehouseChart = () => {
  if (!warehouseChart.value) return
  if (!warehouseChartInstance) warehouseChartInstance = echarts.init(warehouseChart.value)
  warehouseChartInstance.setOption({
    color: ['#1677ff'],
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: '3%', right: '4%', bottom: '12%', containLabel: true },
    xAxis: {
      type: 'category',
      data: warehouseStock.value.map(item => item.warehouseName),
      axisLabel: { interval: 0, rotate: warehouseStock.value.length > 4 ? 20 : 0 }
    },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { type: 'dashed', color: '#eee' } } },
    series: [{
      name: '库存数量',
      type: 'bar',
      barMaxWidth: 34,
      itemStyle: { borderRadius: [4, 4, 0, 0] },
      data: warehouseStock.value.map(item => item.stock)
    }]
  }, true)
}

const recentFlowLabel = (item, index) => {
  const time = String(item.createTime || '').slice(5, 16)
  return `${time || `流水${index + 1}`}\n${item.productName || '-'}`
}

const renderRecentFlowChart = () => {
  if (!recentFlowChart.value) return
  if (!recentFlowChartInstance) recentFlowChartInstance = echarts.init(recentFlowChart.value)
  const rows = recentFlows.value.slice(0, 10).reverse()
  recentFlowChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params) => {
        const item = rows[params?.[0]?.dataIndex] || {}
        return [
          `${item.createTime || '-'}`,
          `业务：${item.bizType || '-'}`,
          `商品：${item.productName || '-'}`,
          `仓库：${item.warehouseName || '-'}`,
          `变动：${item.changeNum}`,
          `变动后库存：${item.afterStock}`
        ].join('<br/>')
      }
    },
    grid: { left: '3%', right: '4%', top: 28, bottom: 56, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map(recentFlowLabel),
      axisLabel: { interval: 0, lineHeight: 16 }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
    },
    series: [{
      name: '库存变动',
      type: 'bar',
      barMaxWidth: 28,
      data: rows.map(item => ({
        value: item.changeNum,
        itemStyle: {
          color: Number(item.changeNum) >= 0 ? '#52c41a' : '#f5222d',
          borderRadius: Number(item.changeNum) >= 0 ? [4, 4, 0, 0] : [0, 0, 4, 4]
        }
      }))
    }]
  }, true)
}

const loadData = async () => {
  if (!localStorage.getItem('token')) return
  loading.value = true
  try {
    const data = await getDashboardData()
    if (!isAlive || !localStorage.getItem('token')) return
    dashboardRole.value = data.role || ''
    profile.value = data.profile || {}
    summary.value = data.summary || {}
    metricGroups.value = data.metricGroups || []
    amountCards.value = data.amountCards || []
    todo.value = data.todo || []
    flowTrend.value = normalizeRowNumbers(data.flowTrend, ['inbound', 'outbound'])
    warehouseStock.value = normalizeRowNumbers(data.warehouseStock, ['stock'])
    recentFlows.value = normalizeRowNumbers(data.recentFlows, ['changeNum', 'beforeStock', 'afterStock'])
    await nextTick()
    if (!isAlive || !localStorage.getItem('token')) return
    renderFlowChart()
    renderWarehouseChart()
    renderRecentFlowChart()
  } catch (error) {
    if (!error?.__aborted && localStorage.getItem('token')) {
      ElMessage.error('获取仪表盘数据失败')
    }
  } finally {
    if (isAlive) loading.value = false
  }
}

const handleResize = () => {
  flowChartInstance?.resize()
  warehouseChartInstance?.resize()
  recentFlowChartInstance?.resize()
}

onMounted(() => {
  loadData()
  loadDashboardAi()
  loadNotifications()
  window.addEventListener('resize', handleResize)
  window.addEventListener('wms-notification-updated', handleNotificationUpdated)
})

onUnmounted(() => {
  isAlive = false
  flowChartInstance?.dispose()
  warehouseChartInstance?.dispose()
  recentFlowChartInstance?.dispose()
  window.removeEventListener('resize', handleResize)
  window.removeEventListener('wms-notification-updated', handleNotificationUpdated)
})
</script>

<style scoped>
.page-container {
  padding: 20px;
  background: #f2f3f5;
  min-height: calc(100vh - 100px);
}

.page-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.page-head h2 {
  margin: 0 0 6px;
  color: #1f2d3d;
  font-size: 22px;
}

.page-head p {
  margin: 0;
  color: #8c8c8c;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.metric-card,
.amount-card,
.panel-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
}

.metric-card,
.amount-card {
  padding: 16px 18px;
}

.metric-card.clickable,
.amount-card.clickable {
  cursor: pointer;
  transition: transform .15s ease, box-shadow .15s ease, border-color .15s ease;
}

.metric-card.clickable:hover,
.amount-card.clickable:hover {
  border-color: #91caff;
  box-shadow: 0 6px 18px rgba(22, 119, 255, .12);
  transform: translateY(-1px);
}

.metric-card span,
.amount-card span {
  display: block;
  margin-bottom: 8px;
  color: #8c8c8c;
  font-size: 13px;
}

.metric-card strong,
.amount-card strong {
  display: block;
  color: #1f2d3d;
  font-size: 24px;
  line-height: 1.2;
}

.metric-card small,
.amount-card small {
  display: block;
  margin-top: 8px;
  color: #a8abb2;
}

.metric-card.warning strong {
  color: #fa8c16;
}

.positive {
  color: #52c41a !important;
}

.negative {
  color: #f5222d !important;
}

.amount-grid,
.panel-grid,
.table-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.chart-box {
  height: 320px;
}

.recent-flow-chart {
  height: 340px;
}

:deep(.el-card__header) {
  font-weight: 600;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.panel-actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.notification-card {
  margin-bottom: 0;
}

.dashboard-notification-list {
  max-height: 292px;
  overflow-y: auto;
}

.dashboard-notification-item {
  width: 100%;
  min-height: 64px;
  border: 0;
  border-bottom: 1px solid #f0f2f5;
  background: transparent;
  display: grid;
  grid-template-columns: 10px minmax(0, 1fr) 126px;
  gap: 12px;
  align-items: center;
  padding: 12px 4px;
  color: inherit;
  text-align: left;
  cursor: pointer;
}

.dashboard-notification-item:last-child {
  border-bottom: 0;
}

.dashboard-notification-item:hover {
  background: #f7faff;
}

.notice-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: transparent;
}

.dashboard-notification-item.unread .notice-dot {
  background: #1677ff;
}

.notice-main {
  min-width: 0;
  display: grid;
  gap: 5px;
}

.notice-main strong {
  color: #1f2d3d;
  font-size: 14px;
}

.notice-main small {
  color: #4e5969;
  line-height: 1.5;
}

.notice-meta {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  min-width: 0;
}

.notice-meta em {
  color: #a8abb2;
  font-size: 12px;
  font-style: normal;
  white-space: nowrap;
}

:deep(.todo-table .el-table__row) {
  cursor: pointer;
}

@media (max-width: 1100px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .metric-grid,
  .amount-grid,
  .panel-grid,
  .table-grid {
    grid-template-columns: 1fr;
  }

  .page-head {
    align-items: flex-start;
    flex-direction: column;
    gap: 12px;
  }

  .dashboard-notification-item {
    grid-template-columns: 10px minmax(0, 1fr);
  }

  .notice-meta {
    grid-column: 2;
    justify-content: flex-start;
  }
}
</style>

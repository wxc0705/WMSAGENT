<template>
  <div class="stock-in-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="入库单列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">入库单总数</div>
              <div class="stat-value">{{ stockInStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">待确认入库</div>
              <div class="stat-value">{{ stockInStats.pending }}</div>
              <div class="stat-desc">仓库专员待确认</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">已完成入库</div>
              <div class="stat-value">{{ stockInStats.done }}</div>
              <div class="stat-desc">已写入库存台账</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">今日确认数量</div>
              <div class="stat-value">{{ stockInStats.todayDoneQty }}</div>
              <div class="stat-desc">按确认时间统计</div>
            </div>
          </div>

          <div class="table-toolbar">
            <div class="left-tools">
              <el-radio-group v-model="query.statusTab" @change="handleImmediateSearch" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="NEW">待确认</el-radio-button>
                <el-radio-button value="DONE">已完成</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索入库单号/供应商/仓库/创建人/备注"
                class="search-input"
                clearable
                @input="handleSearch"
                @keyup.enter="handleImmediateSearch"
              >
                <template #prefix>
                  <el-icon><Search /></el-icon>
                </template>
              </el-input>

              <el-button @click="advancedVisible = !advancedVisible">
                高级筛选                <el-tag v-if="advancedFilterCount" size="small" type="primary" effect="plain">{{ advancedFilterCount }}</el-tag>
              </el-button>
              <el-button @click="handleResetFilters">重置</el-button>
            </div>
            <div class="right-tools">
              <el-button @click="loadStockIns">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.sourceType" placeholder="来源类型" clearable>
              <el-option v-for="item in sourceOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-select v-model="query.warehouseId" placeholder="仓库" filterable clearable>
              <el-option v-for="item in warehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
            </el-select>
            <el-select v-model="query.supplierId" placeholder="供应商" filterable clearable>
              <el-option v-for="item in supplierOptions" :key="item.id" :label="item.supplierName" :value="item.id" />
            </el-select>
            <el-date-picker
              v-model="query.dateRange"
              type="daterange"
              range-separator="至" start-placeholder="创建开始" end-placeholder="创建结束"
              value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              clearable
            />
            <el-button type="primary" @click="handleImmediateSearch">查询</el-button>
          </div>

          <el-table
            v-loading="loading"
            :data="pagedData"
            :header-cell-style="tableHeaderCellStyle"
            style="width: 100%"
            border
            stripe
          >
            <el-table-column prop="inNo" label="入库单号" min-width="150" />
            <el-table-column prop="sourceType" label="来源" width="110" align="center">
              <template #default="{ row }">{{ sourceText(row.sourceType) }}</template>
            </el-table-column>
            <el-table-column prop="warehouseName" label="仓库" min-width="130" show-overflow-tooltip />
            <el-table-column prop="supplier" label="供应商" min-width="150" show-overflow-tooltip />
            <el-table-column prop="totalNum" label="入库数量" width="90" align="right" />
            <el-table-column prop="status" label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createUserName" label="创建人" width="110" />
            <el-table-column label="创建时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="确认时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.approveTime) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="操作" width="160" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)" v-if="hasPermission('stockInApproval:view')">
                  查看
                </el-button>
                <el-button link type="success" size="small" @click="confirm(row)" v-if="canConfirm(row)">
                  确认入库
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-container" v-if="pagination.total > 0">
            <el-pagination
              v-model:current-page="pagination.currentPage"
              v-model:page-size="pagination.pageSize"
              :page-sizes="[10, 20, 50, 100]"
              layout="total, sizes, prev, pager, next, jumper"
              :total="pagination.total"
              @size-change="handleSizeChange"
              @current-change="handleCurrentChange"
              background
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="入库执行分析" name="analysis" v-if="hasPermission('stockInApproval:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>采购入库单</span>
              <strong>{{ stockInStats.purchaseCount }}</strong>
            </div>
            <div class="summary-item">
              <span>采购入库数量</span>
              <strong>{{ stockInStats.purchaseQty }}</strong>
            </div>
            <div class="summary-item">
              <span>待确认入库数量</span>
              <strong>{{ stockInStats.pendingQty }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">仓库入库数量排行</div>
              <div ref="warehouseChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">入库状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('stockInApproval:view')"
      type="stockIn"
      filename="入库单列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="detailVisible" title="入库单详情" width="900px">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="入库单号">{{ detail.inNo }}</el-descriptions-item>
        <el-descriptions-item label="来源">{{ sourceText(detail.sourceType) }}</el-descriptions-item>
        <el-descriptions-item label="来源ID">{{ detail.sourceId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="仓库">{{ detail.warehouseName || detail.warehouseId }}</el-descriptions-item>
        <el-descriptions-item label="供应">{{ detail.supplier || '-' }}</el-descriptions-item>
        <el-descriptions-item label="总数">{{ detail.totalNum }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="创建">{{ detail.createUserName || detail.createUser }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="确认时间">{{ formatDateTime(detail.approveTime) }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail.remark || '-' }}</el-descriptions-item>
      </el-descriptions>

      <div class="section-title">入库明细</div>
      <el-table :data="detail.items || []" border stripe>
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="spec" label="规格" min-width="120" />
        <el-table-column prop="quantity" label="数量" width="90" align="right" />
        <el-table-column prop="locationCode" label="库位" width="120" />
      </el-table>

      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button type="success" @click="confirm(detail)" v-if="canConfirm(detail)">确认入库</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import echarts from '../../utils/echarts.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { RefreshRight, Search } from '@element-plus/icons-vue'
import ExportButton from '../../components/ExportButton.vue'
import { confirmStockIn, getStockInList } from '../../api/stockIn.js'
import { getSupplierList } from '../../api/supplier.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { formatDateTime } from '../../utils/date.js'
import { hasPermission } from '../../utils/permission.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const advancedVisible = ref(false)
const loading = ref(false)
const stockInRows = ref([])
const suppliers = ref([])
const warehouses = ref([])
const searchTimer = ref(null)
const detailVisible = ref(false)
const detail = reactive({})
const warehouseChartRef = ref(null)
const statusChartRef = ref(null)
let warehouseChartInstance = null
let statusChartInstance = null

const query = reactive({
  statusTab: 'all',
  search: '',
  sourceType: '',
  warehouseId: null,
  supplierId: null,
  dateRange: []
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const sourceOptions = [
  { label: '采购入库', value: 'PURCHASE' },
  { label: '调拨入库', value: 'TRANSFER' },
  { label: '其他入库', value: 'OTHER' }
]

const supplierOptions = computed(() => {
  const optionMap = new Map()
  suppliers.value.forEach((item) => {
    if (item?.id !== undefined && item?.id !== null) {
      optionMap.set(item.id, {
        id: item.id,
        supplierName: item.supplierName || item.supplier || item.name || String(item.id)
      })
    }
  })
  stockInRows.value.forEach((row) => {
    if (row?.supplierId !== undefined && row?.supplierId !== null) {
      optionMap.set(row.supplierId, {
        id: row.supplierId,
        supplierName: row.supplier || row.supplierName || String(row.supplierId)
      })
    }
  })
  return Array.from(optionMap.values())
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return stockInRows.value.slice(start, start + pagination.pageSize)
})

const stockInStats = computed(() => {
  const rows = stockInRows.value
  const today = formatDateTime(new Date()).slice(0, 10)
  const pendingRows = rows.filter((row) => canConfirmStatus(row.status))
  const doneRows = rows.filter((row) => row.status === 'DONE')
  return {
    total: rows.length,
    pending: pendingRows.length,
    done: doneRows.length,
    pendingQty: pendingRows.reduce((sum, row) => sum + numberValue(row.totalNum), 0),
    todayDoneQty: doneRows
      .filter((row) => String(row.approveTime || '').slice(0, 10) === today)
      .reduce((sum, row) => sum + numberValue(row.totalNum), 0),
    purchaseCount: rows.filter((row) => row.sourceType === 'PURCHASE').length,
    purchaseQty: rows
      .filter((row) => row.sourceType === 'PURCHASE')
      .reduce((sum, row) => sum + numberValue(row.totalNum), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.sourceType,
    query.warehouseId ? 'warehouse' : '',
    query.supplierId ? 'supplier' : '',
    query.dateRange?.length ? 'date' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: query.statusTab === 'all' ? '' : query.statusTab,
    sourceType: query.sourceType,
    warehouseId: query.warehouseId,
    supplierId: query.supplierId
  }
  if (query.dateRange?.length === 2) {
    params.startDate = query.dateRange[0]
    params.endDate = query.dateRange[1]
  }
  Object.keys(params).forEach((key) => {
    if (params[key] === '' || params[key] === undefined || params[key] === null) delete params[key]
  })
  return params
}

async function loadStockIns() {
  loading.value = true
  try {
    const result = await getStockInList(buildQueryParams())
    stockInRows.value = unwrap(result)
    pagination.total = stockInRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载入库单失败', error)
    stockInRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [warehouseResult, supplierResult] = await Promise.allSettled([
    getWarehouseList({}),
    hasPermission('supplier:view') ? getSupplierList({}) : Promise.resolve([])
  ])

  warehouses.value = warehouseResult.status === 'fulfilled' ? unwrap(warehouseResult.value) : []
  suppliers.value = supplierResult.status === 'fulfilled' ? unwrap(supplierResult.value) : []

  if (warehouseResult.status === 'rejected') {
    console.error('load warehouse options failed', warehouseResult.reason)
  }
}

function handleSearch() {
  clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(handleImmediateSearch, 300)
}

function handleImmediateSearch() {
  pagination.currentPage = 1
  loadStockIns()
}

function handleResetFilters() {
  Object.assign(query, {
    statusTab: 'all',
    search: '',
    sourceType: '',
    warehouseId: null,
    supplierId: null,
    dateRange: []
  })
  handleImmediateSearch()
}

function handleSizeChange(size) {
  pagination.pageSize = size
  pagination.currentPage = 1
}

function handleCurrentChange(page) {
  pagination.currentPage = page
}

function openDetail(row) {
  Object.assign(detail, row)
  detailVisible.value = true
}

async function confirm(row) {
  await ElMessageBox.confirm(`确认入库单?${row.inNo || row.id} 并写入库存？`, '确认入库', { type: 'warning' })
  await confirmStockIn(row.id)
  ElMessage.success('入库确认完成，库存已更新')
  detailVisible.value = false
  loadStockIns()
}

function canConfirm(row) {
  return canConfirmStatus(row.status) && hasPermission('stockInApproval:approve')
}

function canConfirmStatus(status) {
  return ['NEW', 'APPROVED'].includes(status)
}

function statusText(status) {
  return {
    NEW: '待确认',
    PENDING: '待审核',
    APPROVED: '已审核',
    REJECTED: '已驳回',
    DONE: '已完成',
    PROCESSING: '处理中'
  }[status] || status || '-'
}

function statusType(status) {
  return {
    NEW: 'warning',
    PENDING: 'warning',
    APPROVED: 'primary',
    REJECTED: 'danger',
    DONE: 'success',
    PROCESSING: 'info'
  }[status] || 'info'
}

function sourceText(sourceType) {
  return {
    PURCHASE: '采购入库',
    TRANSFER: '调拨入库',
    OTHER: '其他入库'
  }[sourceType] || sourceType || '-'
}

function stockInIssue(row) {
  if (canConfirmStatus(row.status)) return '待仓库确认，确认后写入库存台账'
  if (row.status === 'PROCESSING') return '系统正在处理，请稍后刷新'
  if (row.status === 'DONE') return '入库已完成'
  return '状态需复核'
}

function stockInPriority(row) {
  if (canConfirmStatus(row.status)) return 1
  if (row.status === 'PROCESSING') return 2
  if (row.status === 'DONE') return 9
  return 5
}

function renderCharts() {
  nextTick(() => {
    renderWarehouseChart()
    renderStatusChart()
  })
}

function renderWarehouseChart() {
  if (!warehouseChartRef.value) return
  if (!warehouseChartInstance) warehouseChartInstance = echarts.init(warehouseChartRef.value)
  const warehouseMap = new Map()
  stockInRows.value.forEach((row) => {
    const name = row.warehouseName || row.warehouseId || '-'
    const item = warehouseMap.get(name) || { name, qty: 0, count: 0 }
    item.qty += numberValue(row.totalNum)
    item.count += 1
    warehouseMap.set(name, item)
  })
  const rows = [...warehouseMap.values()].sort((a, b) => b.qty - a.qty).slice(0, 8)
  warehouseChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const unit = item.seriesName === '入库数量' ? '' : '单'
          return `${item.marker}${item.seriesName}: ${item.value}${unit}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { top: 0 },
    grid: { left: 48, right: 64, top: 48, bottom: 46, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.name),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        name: '入库数量',
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '入库单数',
        axisLabel: { formatter: '{value}单' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '入库数量',
        type: 'bar',
        data: rows.map((item) => item.qty),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '入库单数',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.count),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#f59e0b' },
        lineStyle: { color: '#f59e0b', width: 2 }
      }
    ]
  }, true)
}

function renderStatusChart() {
  if (!statusChartRef.value) return
  if (!statusChartInstance) statusChartInstance = echarts.init(statusChartRef.value)
  const statuses = ['NEW', 'DONE', 'PROCESSING', 'REJECTED']
  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#f59e0b', '#22c55e', '#1677ff', '#ef4444'],
    series: [
      {
        name: '入库状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: statuses.map((status) => ({
          name: statusText(status),
          value: stockInRows.value.filter((row) => row.status === status).length
        }))
      }
    ]
  }, true)
}

function resizeCharts() {
  warehouseChartInstance?.resize()
  statusChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(async () => {
  await loadOptions()
  await loadStockIns()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  warehouseChartInstance?.dispose()
  statusChartInstance?.dispose()
})
</script>

<style scoped>
.page-container {
  padding: 20px;
  background-color: #f0f2f5;
  min-height: calc(100vh - 60px);
}

.content-card {
  border-radius: 8px;
  border: none;
  min-height: 500px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 18px;
}

.stat-card {
  min-height: 104px;
  padding: 18px 20px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
}

.stat-label {
  color: #8a96a3;
  font-size: 14px;
}

.stat-value {
  margin-top: 10px;
  color: #102033;
  font-size: 28px;
  font-weight: 700;
  line-height: 1;
}

.stat-desc {
  margin-top: 10px;
  color: #9aa5b1;
  font-size: 13px;
}

.stat-card.success .stat-value {
  color: #22c55e;
}

.stat-card.warning .stat-value {
  color: #f59e0b;
}

.stat-card.amount .stat-value {
  color: #1677ff;
}

.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 14px;
  padding-bottom: 12px;
}

.left-tools,
.right-tools {
  display: flex;
  align-items: center;
  gap: 12px;
}

.left-tools {
  flex-wrap: wrap;
}

.search-input {
  width: 360px;
}

.advanced-panel {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 14px 16px;
  margin-bottom: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background-color: #fafafa;
}

.advanced-panel :deep(.el-select) {
  width: 160px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

.analysis-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 18px;
}

.summary-item {
  padding: 16px 18px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background-color: #fff;
}

.summary-item span {
  display: block;
  color: #8a96a3;
  font-size: 14px;
}

.summary-item strong {
  display: block;
  margin-top: 8px;
  color: #102033;
  font-size: 24px;
}

.analysis-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 16px;
  margin-bottom: 18px;
}

.chart-panel {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background-color: #fff;
}

.panel-title {
  padding: 14px 16px;
  border-bottom: 1px solid #edf0f5;
  color: #102033;
  font-size: 16px;
  font-weight: 700;
}

.chart-box {
  height: 320px;
}

.section-title {
  margin: 18px 0 12px;
  padding-left: 8px;
  border-left: 3px solid #1677ff;
  font-weight: 600;
}

:deep(.el-tabs__item.is-active) {
  color: #1677ff;
  font-weight: 600;
}

:deep(.el-tabs__active-bar) {
  background-color: #1677ff;
}

:deep(.el-tabs__item:hover) {
  color: #4096ff;
}

:deep(.el-radio-button__orig-radio:checked + .el-radio-button__inner) {
  background-color: #1677ff;
  border-color: #1677ff;
  box-shadow: -1px 0 0 0 #1677ff;
}

:deep(.el-table .el-button--small) {
  padding: 4px 6px;
}

@media (max-width: 1200px) {
  .stat-grid,
  .analysis-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .analysis-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .stat-grid,
  .analysis-summary {
    grid-template-columns: 1fr;
  }

  .table-toolbar,
  .left-tools,
  .right-tools {
    align-items: stretch;
    flex-direction: column;
  }

  .search-input {
    width: 100%;
  }

  .advanced-panel :deep(.el-select),
  .advanced-panel :deep(.el-date-editor) {
    width: 100%;
  }
}
</style>

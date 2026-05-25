<template>
  <div class="stock-take-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="盘点单列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">盘点单总数</div>
              <div class="stat-value">{{ stockTakeStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">待盘点</div>
              <div class="stat-value">{{ stockTakeStats.pending }}</div>
              <div class="stat-desc">可录入实盘库存</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">已确认</div>
              <div class="stat-value">{{ stockTakeStats.confirmed }}</div>
              <div class="stat-desc">已调整库存台账</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">差异明细数</div>
              <div class="stat-value">{{ stockTakeStats.diffCount }}</div>
              <div class="stat-desc">盘盈/盘亏明细数量</div>
            </div>
          </div>

          <div class="table-toolbar">
            <div class="left-tools">
              <el-radio-group v-model="query.statusTab" @change="handleImmediateSearch" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="NEW">待盘点</el-radio-button>
                <el-radio-button value="PROCESSING">处理中</el-radio-button>
                <el-radio-button value="CONFIRMED">已确认</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索盘点单号/仓库/创建人"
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
                高级筛选
                <el-tag v-if="advancedFilterCount" size="small" type="primary" effect="plain">{{ advancedFilterCount }}</el-tag>
              </el-button>
              <el-button @click="handleResetFilters">重置</el-button>
            </div>
            <div class="right-tools">
              <el-button @click="loadStockTakes">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="openCreate" v-if="hasPermission('inventoryCheck:add')">
                <el-icon><Plus /></el-icon>
                新增盘点单
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.warehouseId" placeholder="盘点仓库" filterable clearable>
              <el-option v-for="item in warehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
            </el-select>
            <el-date-picker
              v-model="query.dateRange"
              type="daterange"
              range-separator="至"
              start-placeholder="创建开始"
              end-placeholder="创建结束"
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
            <el-table-column prop="takeNo" label="盘点单号" min-width="150" />
            <el-table-column prop="warehouseName" label="仓库" min-width="130" show-overflow-tooltip />
            <el-table-column prop="itemCount" label="盘点库位" width="100" align="right" />
            <el-table-column prop="totalSystemStock" label="系统数" width="100" align="right" />
            <el-table-column prop="totalRealStock" label="实盘数" width="100" align="right" />
            <el-table-column prop="diffCount" label="差异明细" width="100" align="right" />
            <el-table-column prop="status" label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createUserName" label="创建人" width="110" />
            <el-table-column label="创建时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="170" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)" v-if="hasPermission('inventoryCheck:view')">
                  查看
                </el-button>
                <el-button link type="success" size="small" @click="finish(row)" v-if="canConfirm(row)">
                  确认盘点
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

        <el-tab-pane label="盘点差异分析" name="analysis" v-if="hasPermission('inventoryCheck:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>盘盈数量</span>
              <strong>{{ stockTakeStats.profitNum }}</strong>
            </div>
            <div class="summary-item">
              <span>盘亏数量</span>
              <strong>{{ stockTakeStats.lossNum }}</strong>
            </div>
            <div class="summary-item">
              <span>待确认差异明细</span>
              <strong>{{ stockTakeStats.pendingDiffCount }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">仓库盘点差异</div>
              <div ref="warehouseChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">盘点状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('inventoryCheck:view')"
      type="stockTake"
      filename="盘点单列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="createVisible" title="新增盘点单" width="520px">
      <el-form label-width="96px">
        <el-form-item label="盘点仓库" required>
          <el-select v-model="createForm.warehouseId" filterable placeholder="选择仓库" style="width: 100%">
            <el-option v-for="item in activeWarehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreate" :loading="submitLoading">生成盘点单</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="盘点单详情" width="980px">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="盘点单号">{{ detail.takeNo }}</el-descriptions-item>
        <el-descriptions-item label="仓库">{{ detail.warehouseName || detail.warehouseId }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="盘点库位">{{ detail.itemCount || detail.items?.length || 0 }}</el-descriptions-item>
        <el-descriptions-item label="盘盈数量">{{ detail.profitNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="盘亏数量">{{ detail.lossNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="创建时间" :span="3">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
      </el-descriptions>

      <div class="section-title">盘点明细</div>
      <el-table :data="detail.items || []" border stripe>
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="locationCode" label="库位" width="120" />
        <el-table-column prop="systemStock" label="系统库存" width="110" align="right" />
        <el-table-column label="实盘库存" width="160" align="center">
          <template #default="{ row }">
            <el-input-number
              v-model="row.realStock"
              :min="0"
              :disabled="detail.status !== 'NEW'"
              style="width: 120px"
              @change="updateDiff(row)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="diffNum" label="差异" width="100" align="center">
          <template #default="{ row }">
            <span :class="{ profit: row.diffNum > 0, loss: row.diffNum < 0 }">{{ row.diffNum > 0 ? '+' : '' }}{{ row.diffNum }}</span>
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="90"
          align="center"
          v-if="detail.status === 'NEW' && hasPermission('inventoryCheck:edit')"
        >
          <template #default="{ row }">
            <el-button link type="primary" @click="saveItem(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button @click="saveAllItems" v-if="detail.status === 'NEW' && hasPermission('inventoryCheck:edit')">保存全部</el-button>
        <el-button type="success" @click="finish(detail)" v-if="canConfirm(detail)">确认盘点</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import echarts from '../../utils/echarts.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, RefreshRight, Search } from '@element-plus/icons-vue'
import ExportButton from '../../components/ExportButton.vue'
import { createStockTake, finishStockTake, getStockTakeList, updateStockTakeItem } from '../../api/stockTake.js'
import { formatDateTime } from '../../utils/date.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { hasPermission } from '../../utils/permission.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const advancedVisible = ref(false)
const loading = ref(false)
const submitLoading = ref(false)
const stockTakeRows = ref([])
const warehouses = ref([])
const searchTimer = ref(null)
const createVisible = ref(false)
const detailVisible = ref(false)
const createForm = reactive({ warehouseId: null })
const detail = reactive({})
const warehouseChartRef = ref(null)
const statusChartRef = ref(null)
let warehouseChartInstance = null
let statusChartInstance = null

const query = reactive({
  statusTab: 'all',
  search: '',
  warehouseId: null,
  dateRange: []
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const activeWarehouses = computed(() => warehouses.value.filter((item) => Number(item.status ?? 1) === 1))

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return stockTakeRows.value.slice(start, start + pagination.pageSize)
})

const stockTakeStats = computed(() => {
  const rows = stockTakeRows.value
  const pendingRows = rows.filter((row) => row.status === 'NEW')
  return {
    total: rows.length,
    pending: pendingRows.length,
    confirmed: rows.filter((row) => row.status === 'CONFIRMED').length,
    diffCount: rows.reduce((sum, row) => sum + numberValue(row.diffCount), 0),
    pendingDiffCount: pendingRows.reduce((sum, row) => sum + numberValue(row.diffCount), 0),
    profitNum: rows.reduce((sum, row) => sum + numberValue(row.profitNum), 0),
    lossNum: rows.reduce((sum, row) => sum + numberValue(row.lossNum), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.warehouseId ? 'warehouse' : '',
    query.dateRange?.length ? 'date' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: query.statusTab === 'all' ? '' : query.statusTab,
    warehouseId: query.warehouseId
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

async function loadStockTakes() {
  loading.value = true
  try {
    const result = await getStockTakeList(buildQueryParams())
    stockTakeRows.value = unwrap(result)
    pagination.total = stockTakeRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载盘点单失败', error)
    stockTakeRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const warehouseResult = await getWarehouseList({})
  warehouses.value = unwrap(warehouseResult)
}

function handleSearch() {
  clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(handleImmediateSearch, 300)
}

function handleImmediateSearch() {
  pagination.currentPage = 1
  loadStockTakes()
}

function handleResetFilters() {
  Object.assign(query, {
    statusTab: 'all',
    search: '',
    warehouseId: null,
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

function openCreate() {
  createForm.warehouseId = null
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.warehouseId) {
    ElMessage.warning('请选择盘点仓库')
    return
  }
  submitLoading.value = true
  try {
    await createStockTake({ warehouseId: createForm.warehouseId })
    ElMessage.success('盘点单已生成')
    createVisible.value = false
    loadStockTakes()
  } finally {
    submitLoading.value = false
  }
}

function openDetail(row) {
  Object.keys(detail).forEach((key) => delete detail[key])
  Object.assign(detail, JSON.parse(JSON.stringify(row)))
  detailVisible.value = true
}

function updateDiff(row) {
  row.diffNum = numberValue(row.realStock) - numberValue(row.systemStock)
  refreshDetailStats()
}

function refreshDetailStats() {
  const items = detail.items || []
  detail.itemCount = items.length
  detail.totalSystemStock = items.reduce((sum, item) => sum + numberValue(item.systemStock), 0)
  detail.totalRealStock = items.reduce((sum, item) => sum + numberValue(item.realStock), 0)
  detail.diffCount = items.filter((item) => numberValue(item.diffNum) !== 0).length
  detail.profitNum = items.reduce((sum, item) => sum + Math.max(0, numberValue(item.diffNum)), 0)
  detail.lossNum = items.reduce((sum, item) => sum + Math.max(0, -numberValue(item.diffNum)), 0)
}

async function saveItem(row) {
  await updateStockTakeItem({ itemId: row.id, realStock: row.realStock })
  ElMessage.success('实盘数已保存')
  updateDiff(row)
}

async function saveAllItems() {
  if (!detail.items?.length) return
  for (const item of detail.items) {
    await updateStockTakeItem({ itemId: item.id, realStock: item.realStock })
  }
  ElMessage.success('实盘数已全部保存')
  refreshDetailStats()
}

async function finish(row) {
  await ElMessageBox.confirm(`确认盘点单 ${row.takeNo || row.id} 并调整库存？`, '确认盘点', { type: 'warning' })
  if (detailVisible.value && detail.items?.length) {
    for (const item of detail.items) {
      await updateStockTakeItem({ itemId: item.id, realStock: item.realStock })
    }
  }
  await finishStockTake(row.id)
  ElMessage.success('盘点已确认，库存已更新')
  detailVisible.value = false
  loadStockTakes()
}

function canConfirm(row) {
  return row.status === 'NEW' && hasPermission('inventoryCheck:edit')
}

function statusText(status) {
  return {
    NEW: '待盘点',
    PROCESSING: '处理中',
    CONFIRMED: '已确认',
    CANCELLED: '已取消'
  }[status] || status || '-'
}

function statusType(status) {
  return {
    NEW: 'warning',
    PROCESSING: 'info',
    CONFIRMED: 'success',
    CANCELLED: 'info'
  }[status] || 'info'
}

function stockTakeIssue(row) {
  if (row.status === 'NEW' && numberValue(row.diffCount) > 0) return '存在盘点差异，确认后会调整库存'
  if (row.status === 'NEW') return '可录入实盘数后确认盘点'
  if (row.status === 'PROCESSING') return '系统正在处理，请稍后刷新'
  if (row.status === 'CONFIRMED') return '盘点已确认'
  return '状态需复核'
}

function stockTakePriority(row) {
  if (row.status === 'NEW' && numberValue(row.diffCount) > 0) return 1
  if (row.status === 'NEW') return 2
  if (row.status === 'PROCESSING') return 3
  if (row.status === 'CONFIRMED') return 9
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
  stockTakeRows.value.forEach((row) => {
    const name = row.warehouseName || row.warehouseId || '-'
    const item = warehouseMap.get(name) || { name, diffCount: 0, profitNum: 0, lossNum: 0 }
    item.diffCount += numberValue(row.diffCount)
    item.profitNum += numberValue(row.profitNum)
    item.lossNum += numberValue(row.lossNum)
    warehouseMap.set(name, item)
  })
  const rows = [...warehouseMap.values()].sort((a, b) => b.diffCount - a.diffCount).slice(0, 8)
  warehouseChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => `${item.marker}${item.seriesName}: ${item.value}`)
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
        name: '差异明细数',
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '盘点数量',
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '差异明细数',
        type: 'bar',
        data: rows.map((item) => item.diffCount),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '盘盈数量',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.profitNum),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#22c55e' },
        lineStyle: { color: '#22c55e', width: 2 }
      },
      {
        name: '盘亏数量',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.lossNum),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#ef4444' },
        lineStyle: { color: '#ef4444', width: 2 }
      }
    ]
  }, true)
}

function renderStatusChart() {
  if (!statusChartRef.value) return
  if (!statusChartInstance) statusChartInstance = echarts.init(statusChartRef.value)
  const statuses = ['NEW', 'PROCESSING', 'CONFIRMED', 'CANCELLED']
  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#f59e0b', '#1677ff', '#22c55e', '#94a3b8'],
    series: [
      {
        name: '盘点状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: statuses.map((status) => ({
          name: statusText(status),
          value: stockTakeRows.value.filter((row) => row.status === status).length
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
  await loadStockTakes()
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
  width: 340px;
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

.profit {
  color: #16a34a;
  font-weight: 600;
}

.loss {
  color: #dc2626;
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

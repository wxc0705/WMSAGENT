<template>
  <div class="reports-page page-container">
    <el-card shadow="never" class="content-card">
      <div class="report-scope-bar">
        <div>
          <div class="scope-title">{{ scopeTitle }}</div>
          <div class="scope-desc">{{ scopeDescription }}</div>
        </div>
        <el-tag :type="isAdmin ? 'success' : 'warning'" effect="light">{{ scopeBadge }}</el-tag>
      </div>

      <AiInsightCard
        title="AI 报表总结"
        description="根据当前角色、时间范围和报表页签生成经营分析"
        :data="reportsAi"
        :loading="reportsAiLoading"
        :error="reportsAiError"
        :cache-label="reportsAiCacheLabel"
        table-title="经营提醒"
        advice-title="管理建议"
        primary-source="items"
        extra-title="商品流转明细"
        extra-source="productFlow"
        route-fallback="/reports"
        @refresh="refreshReportsAi"
      />

      <el-tabs v-model="activeTab" class="custom-tabs">
        <el-tab-pane v-if="tabVisible('trend')" label="出入库趋势" name="trend">
          <ReportToolbar title="出入库趋势统计" :date-range="dateRange" @query="loadTrendData" />
          <div class="metric-grid">
            <MetricCard label="确认入库数量" :value="trendSummary.inbound" />
            <MetricCard label="确认出库数量" :value="trendSummary.outbound" />
            <MetricCard label="库存净变化" :value="trendSummary.net" :state="trendSummary.net >= 0 ? 'positive' : 'negative'" />
          </div>
          <div v-loading="loading.trend" class="chart-table-panel">
            <div class="chart-panel">
              <div ref="trendChart" class="chart-box"></div>
            </div>
            <el-table class="report-table" :data="trendData" border stripe height="360">
              <el-table-column prop="date" label="日期" min-width="140" />
              <el-table-column prop="inbound" label="确认入库数量" min-width="130" align="right" />
              <el-table-column prop="outbound" label="确认出库数量" min-width="130" align="right" />
              <el-table-column label="净变化" min-width="120" align="right">
                <template #default="{ row }">
                  <span :class="row.net >= 0 ? 'positive' : 'negative'">{{ row.net }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('warehouse')" label="仓库出入库" name="warehouse">
          <ReportToolbar title="各仓库出入库数量" :date-range="dateRange" @query="loadWarehouseData" />
          <div class="metric-grid">
            <MetricCard label="仓库数" :value="warehouseSummary.count" />
            <MetricCard label="入库总量" :value="warehouseSummary.inbound" />
            <MetricCard label="出库总量" :value="warehouseSummary.outbound" />
          </div>
          <div v-loading="loading.warehouse" class="chart-table-panel">
            <div class="chart-panel">
              <div ref="warehouseChart" class="chart-box"></div>
            </div>
            <el-table class="report-table" :data="warehouseData" border stripe height="360">
              <el-table-column prop="warehouseName" label="仓库" min-width="180" show-overflow-tooltip />
              <el-table-column prop="inbound" label="入库数量" min-width="120" align="right" />
              <el-table-column prop="outbound" label="出库数量" min-width="120" align="right" />
              <el-table-column label="净变化" min-width="120" align="right">
                <template #default="{ row }">
                  <span :class="row.net >= 0 ? 'positive' : 'negative'">{{ row.net }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="currentStock" label="当前库存数量" min-width="120" align="right" />
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('product')" label="商品进出库" name="product">
          <ReportToolbar title="商品进出库明细排行" :date-range="dateRange" @query="loadProductData" />
          <div class="metric-grid">
            <MetricCard label="商品数" :value="productSummary.count" />
            <MetricCard label="入库总量" :value="productSummary.inbound" />
            <MetricCard label="出库总量" :value="productSummary.outbound" />
          </div>
          <div v-loading="loading.product" class="chart-table-panel">
            <div class="chart-panel">
              <div ref="productChart" class="chart-box"></div>
            </div>
            <el-table class="report-table" :data="productData" border stripe height="360">
              <el-table-column prop="skuCode" label="SKU" min-width="130" />
              <el-table-column prop="productName" label="商品名称" min-width="180" show-overflow-tooltip />
              <el-table-column prop="unit" label="单位" min-width="80" />
              <el-table-column prop="inbound" label="入库数量" min-width="120" align="right" />
              <el-table-column prop="outbound" label="出库数量" min-width="120" align="right" />
              <el-table-column label="净变化" min-width="120" align="right">
                <template #default="{ row }">
                  <span :class="row.net >= 0 ? 'positive' : 'negative'">{{ row.net }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="currentStock" label="当前库存数量" min-width="120" align="right" />
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('category')" label="库存结构" name="category">
          <StaticToolbar title="当前库存结构" />
          <div class="metric-grid two">
            <MetricCard label="库存总量" :value="categorySummary.totalStock" />
            <MetricCard label="库存分类数" :value="categorySummary.categoryCount" />
          </div>
          <div v-loading="loading.category" class="chart-table-panel">
            <div class="chart-panel">
              <div ref="categoryChart" class="chart-box"></div>
            </div>
            <el-table class="report-table" :data="categoryData" border stripe height="360">
              <el-table-column prop="category" label="分类" min-width="160" />
              <el-table-column prop="stock" label="库存数量" min-width="120" align="right" />
              <el-table-column label="占比" min-width="120" align="right">
                <template #default="{ row }">
                  {{ formatPercent(row.stock, categorySummary.totalStock) }}
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('supplier')" label="供应商采购" name="supplier">
          <StaticToolbar title="供应商采购金额排行" />
          <div class="metric-grid">
            <MetricCard label="采购总金额" :value="formatCurrency(supplierSummary.totalAmount)" />
            <MetricCard label="交易供应商数" :value="supplierSummary.supplierCount" />
            <MetricCard label="最高交易供应商" :value="supplierSummary.topSupplier" />
          </div>
          <div v-loading="loading.supplier" class="chart-table-panel">
            <div class="chart-panel">
              <div ref="supplierChart" class="chart-box"></div>
            </div>
            <el-table class="report-table" :data="supplierData" border stripe height="360">
              <el-table-column type="index" label="排名" width="90" align="center" />
              <el-table-column prop="supplierName" label="供应商" min-width="180" show-overflow-tooltip />
              <el-table-column prop="orderCount" label="采购单数" min-width="120" align="right" />
              <el-table-column label="采购金额" min-width="140" align="right">
                <template #default="{ row }">
                  {{ formatCurrency(row.totalAmount) }}
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup>
import { computed, defineComponent, h, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ElButton, ElDatePicker, ElIcon, ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import echarts from '../../utils/echarts.js'
import AiInsightCard from '../../components/AiInsightCard.vue'
import { getReportsAiSummary } from '../../api/agent.js'
import { useAiAnalysis } from '../../hooks/useAiAnalysis.js'
import { getSystemSettingByKey } from '../../api/system.js'
import { unwrapResult } from '../../utils/apiResult.js'
import {
  getCategoryData,
  getProductFlowData,
  getSupplierData,
  getTrendData,
  getWarehouseFlowData
} from '../../api/reports.js'

const ReportToolbar = defineComponent({
  name: 'ReportToolbar',
  props: {
    title: { type: String, required: true },
    dateRange: { type: Array, required: true }
  },
  emits: ['query'],
  setup(props, { emit }) {
    return () => h('div', { class: 'table-toolbar' }, [
      h('div', { class: 'section-heading' }, [
        h('span', { class: 'heading-accent' }),
        h('div', { class: 'heading-copy' }, [
          h('span', { class: 'tab-title' }, props.title)
        ])
      ]),
      h('div', { class: 'right-tools' }, [
        h(ElDatePicker, {
          modelValue: props.dateRange,
          'onUpdate:modelValue': (value) => {
            props.dateRange.splice(0, props.dateRange.length, ...(value || defaultReportDateRange()))
          },
          type: 'daterange',
          rangeSeparator: '',
          startPlaceholder: '开始日期',
          endPlaceholder: '结束日期',
          valueFormat: 'YYYY-MM-DD',
          class: 'date-range'
        }),
        h(ElButton, { type: 'primary', onClick: () => emit('query') }, {
          default: () => [
            h(ElIcon, null, { default: () => h(Search) }),
            h('span', null, '查询')
          ]
        })
      ])
    ])
  }
})

const StaticToolbar = defineComponent({
  name: 'StaticToolbar',
  props: { title: { type: String, required: true } },
  setup(props) {
    return () => h('div', { class: 'table-toolbar' }, [
      h('div', { class: 'section-heading' }, [
        h('span', { class: 'heading-accent' }),
        h('div', { class: 'heading-copy' }, [
          h('span', { class: 'tab-title' }, props.title)
        ])
      ])
    ])
  }
})

const MetricCard = defineComponent({
  name: 'MetricCard',
  props: {
    label: { type: String, required: true },
    value: { type: [String, Number], required: true },
    state: { type: String, default: '' }
  },
  setup(props) {
    return () => h('div', { class: 'metric-item' }, [
      h('span', { class: 'metric-label' }, props.label),
      h('strong', { class: props.state }, props.value)
    ])
  }
})

const activeTab = ref('trend')
const currentRole = ref(localStorage.getItem('roles') || 'Administrator')
const loading = reactive({
  trend: false,
  warehouse: false,
  product: false,
  category: false,
  supplier: false
})

const defaultReportRangeDays = ref(7)
const dateRange = reactive(defaultReportDateRange())
const trendData = ref([])
const warehouseData = ref([])
const productData = ref([])
const categoryData = ref([])
const supplierData = ref([])

const trendChart = ref(null)
const warehouseChart = ref(null)
const productChart = ref(null)
const categoryChart = ref(null)
const supplierChart = ref(null)

let trendChartInstance = null
let warehouseChartInstance = null
let productChartInstance = null
let categoryChartInstance = null
let supplierChartInstance = null

const reportsAiCacheKey = computed(() => `wms:ai:reports:v2:${activeTab.value}:${dateRange[0] || ''}:${dateRange[1] || ''}:${currentRole.value || ''}`)
const {
  data: reportsAi,
  loading: reportsAiLoading,
  error: reportsAiError,
  cacheLabel: reportsAiCacheLabel,
  load: loadReportsAi,
  refresh: refreshReportsAi
} = useAiAnalysis(
  reportsAiCacheKey,
  () => getReportsAiSummary({
    tab: activeTab.value,
    startDate: dateRange[0],
    endDate: dateRange[1]
  }),
  'AI 报表总结失败'
)

const isAdmin = computed(() => currentRole.value === 'Administrator')
const scopeBadge = computed(() => (isAdmin.value ? '全局数据' : '本人业务'))
const scopeTitle = computed(() => {
  if (isAdmin.value) return '管理员报表视角'
  return {
    'Purchasing Staff': '采购专员报表视角',
    'Sales Staff': '销售专员报表视角',
    'Warehouse Staff': '仓库专员报表视角'
  }[currentRole.value] || '个人报表视角'
})
const scopeDescription = computed(() => {
  if (isAdmin.value) return '当前展示系统全部采购、销售、仓储和库存业务数据。'
  return {
    'Purchasing Staff': '当前仅统计你创建、申请入库或参与审批的采购相关业务。',
    'Sales Staff': '当前仅统计你创建、申请出库或参与审批的销售相关业务。',
    'Warehouse Staff': '当前仅统计你创建或确认执行的入库、出库、调拨和盘点业务。'
  }[currentRole.value] || '当前仅统计与你本人相关的业务数据。'
})

function tabVisible(tab) {
  if (isAdmin.value) return true
  if (tab === 'supplier') return currentRole.value === 'Purchasing Staff'
  return ['trend', 'warehouse', 'product', 'category'].includes(tab)
}

function offsetDate(offset) {
  const date = new Date()
  date.setDate(date.getDate() + offset)
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function defaultReportDateRange() {
  const days = Math.max(1, Number(defaultReportRangeDays.value) || 7)
  return [offsetDate(-(days - 1)), offsetDate(0)]
}

async function loadDefaultReportRangeDays() {
  try {
    const setting = unwrapResult(await getSystemSettingByKey('WMS_REPORT_RANGE_DAYS'), null)
    const days = Number(setting?.settingValue)
    if (Number.isFinite(days) && days > 0) {
      defaultReportRangeDays.value = Math.min(366, Math.floor(days))
      dateRange.splice(0, dateRange.length, ...defaultReportDateRange())
    }
  } catch (error) {
    console.warn('读取报表默认统计天数失败，使用默认 7 天', error)
  }
}

function toNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return new Intl.NumberFormat('zh-CN', {
    style: 'currency',
    currency: 'CNY',
    minimumFractionDigits: 2
  }).format(toNumber(value))
}

function formatPercent(value, total) {
  if (!total) return '0%'
  return `${((toNumber(value) / total) * 100).toFixed(1)}%`
}

function normalizeTrendData(rows = []) {
  return rows.map((item, index) => {
    const inbound = toNumber(item.inbound ?? item.inQuantity ?? item.stockIn)
    const outbound = toNumber(item.outbound ?? item.outQuantity ?? item.stockOut)
    return {
      date: item.date || item.statDate || item.month || `item-${index + 1}`,
      inbound,
      outbound,
      net: inbound - outbound
    }
  })
}

function normalizeWarehouseData(rows = []) {
  return rows.map((item, index) => ({
    warehouseId: item.warehouseId ?? index,
    warehouseName: item.warehouseName || item.name || `warehouse-${index + 1}`,
    inbound: toNumber(item.inbound),
    outbound: toNumber(item.outbound),
    net: toNumber(item.net ?? toNumber(item.inbound) - toNumber(item.outbound)),
    currentStock: toNumber(item.currentStock ?? item.stock)
  }))
}

function normalizeProductData(rows = []) {
  return rows.map((item, index) => ({
    productId: item.productId ?? index,
    skuCode: item.skuCode || `SKU-${index + 1}`,
    productName: item.productName || item.name || `product-${index + 1}`,
    unit: item.unit || '-',
    inbound: toNumber(item.inbound),
    outbound: toNumber(item.outbound),
    net: toNumber(item.net ?? toNumber(item.inbound) - toNumber(item.outbound)),
    currentStock: toNumber(item.currentStock ?? item.stock)
  }))
}

function normalizeCategoryData(rows = []) {
  return rows.map((item, index) => ({
    category: item.category || item.productCategory || item.unit || item.name || `category-${index + 1}`,
    stock: toNumber(item.stock ?? item.quantity ?? item.stockNum ?? item.value)
  }))
}

function normalizeSupplierData(rows = []) {
  return rows.map((item, index) => ({
    supplierName: item.supplierName || item.name || item.supplier || `supplier-${index + 1}`,
    totalAmount: toNumber(item.totalAmount ?? item.amount ?? item.quantity ?? item.value),
    orderCount: toNumber(item.orderCount ?? item.purchaseCount ?? item.count ?? item.orderNum)
  }))
}

const trendSummary = computed(() => summaryByFlow(trendData.value))
const warehouseSummary = computed(() => ({
  ...summaryByFlow(warehouseData.value),
  count: warehouseData.value.length
}))
const productSummary = computed(() => ({
  ...summaryByFlow(productData.value),
  count: productData.value.length
}))
const categorySummary = computed(() => ({
  totalStock: categoryData.value.reduce((sum, item) => sum + item.stock, 0),
  categoryCount: categoryData.value.length
}))
const supplierSummary = computed(() => ({
  totalAmount: supplierData.value.reduce((sum, item) => sum + item.totalAmount, 0),
  supplierCount: supplierData.value.length,
  topSupplier: supplierData.value[0]?.supplierName || '-'
}))

const trendInsights = computed(() => {
  const peak = topFlowItem(trendData.value, 'date')
  return [
    {
      label: '统计范围',
      value: scopeBadge.value,
      desc: scopeDescription.value
    },
    {
      label: '业务峰值',
      value: peak ? peak.date : '-',
      desc: peak ? `当日入库 ${peak.inbound}，出库 ${peak.outbound}` : '当前范围内暂无业务波动'
    },
    {
      label: '流向判断',
      value: trendSummary.value.net >= 0 ? '净入库' : '净出库',
      state: trendSummary.value.net >= 0 ? 'positive' : 'negative',
      desc: `净变化 ${trendSummary.value.net}，用于判断库存压力方向`
    }
  ]
})

const warehouseInsights = computed(() => {
  const top = topFlowItem(warehouseData.value, 'warehouseName')
  const pressure = [...warehouseData.value].sort((a, b) => b.outbound - a.outbound)[0]
  return [
    {
      label: '最活跃仓库',
      value: top ? top.warehouseName : '-',
      desc: top ? `业务量 ${top.inbound + top.outbound}，净变化 ${top.net}` : '当前范围内暂无仓库业务'
    },
    {
      label: '出库压力',
      value: pressure ? pressure.warehouseName : '-',
      state: pressure && pressure.outbound > pressure.inbound ? 'negative' : '',
      desc: pressure ? `出库 ${pressure.outbound}，入库 ${pressure.inbound}` : '暂无出库压力'
    },
    {
      label: '覆盖仓库',
      value: warehouseSummary.value.count,
      desc: isAdmin.value ? '全系统参与统计的仓库数量' : '与你本人业务相关的仓库数量'
    }
  ]
})

const productInsights = computed(() => {
  const top = topFlowItem(productData.value, 'productName')
  const outTop = [...productData.value].sort((a, b) => b.outbound - a.outbound)[0]
  return [
    {
      label: '最高频商品',
      value: top ? top.productName : '-',
      desc: top ? `入库 ${top.inbound}，出库 ${top.outbound}` : '当前范围内暂无商品流转'
    },
    {
      label: '出库最多',
      value: outTop ? outTop.productName : '-',
      state: outTop && outTop.outbound > outTop.inbound ? 'negative' : '',
      desc: outTop ? `出库数量 ${outTop.outbound}，当前库存数量 ${outTop.currentStock}` : '暂无出库商品'
    },
    {
      label: '商品覆盖',
      value: productSummary.value.count,
      desc: isAdmin.value ? '全系统有业务或库存的商品数' : '与你本人业务相关的商品数'
    }
  ]
})

const categoryInsights = computed(() => {
  const top = [...categoryData.value].sort((a, b) => b.stock - a.stock)[0]
  return [
    {
      label: '库存最多分类',
      value: top ? top.category : '-',
      desc: top ? `库存 ${top.stock}，占比 ${formatPercent(top.stock, categorySummary.value.totalStock)}` : '暂无库存分类'
    },
    {
      label: '库存总量',
      value: categorySummary.value.totalStock,
      desc: isAdmin.value ? '当前系统总库存' : '与你本人业务商品相关的库存'
    },
    {
      label: '分类覆盖',
      value: categorySummary.value.categoryCount,
      desc: '按商品分类汇总，不再按单位混算'
    }
  ]
})

const supplierInsights = computed(() => {
  const top = supplierData.value[0]
  return [
    {
      label: '最高采购供应商',
      value: top ? top.supplierName : '-',
      desc: top ? `采购金额 ${formatCurrency(top.totalAmount)}` : '当前暂无采购供应商数据'
    },
    {
      label: '采购总额',
      value: formatCurrency(supplierSummary.value.totalAmount),
      desc: isAdmin.value ? '全系统已审核/已完成采购金额' : '你本人相关采购金额'
    },
    {
      label: '供应商数量',
      value: supplierSummary.value.supplierCount,
      desc: '按供应商汇总采购交易'
    }
  ]
})

function summaryByFlow(rows) {
  const inbound = rows.reduce((sum, item) => sum + item.inbound, 0)
  const outbound = rows.reduce((sum, item) => sum + item.outbound, 0)
  return { inbound, outbound, net: inbound - outbound }
}

function topFlowItem(rows, labelKey) {
  if (!rows.length) return null
  return [...rows].sort((a, b) => {
    const bTotal = toNumber(b.inbound) + toNumber(b.outbound)
    const aTotal = toNumber(a.inbound) + toNumber(a.outbound)
    return bTotal - aTotal || String(a[labelKey] || '').localeCompare(String(b[labelKey] || ''))
  })[0]
}

function emptyGraphic(text) {
  return [{
    type: 'text',
    left: 'center',
    top: 'middle',
    style: { text, fill: '#8c8c8c', fontSize: 14 }
  }]
}

function renderFlowBarChart(instanceRef, domRef, rows, labelKey, emptyText) {
  if (!domRef.value) return null
  const instance = instanceRef || echarts.init(domRef.value)
  const hasStock = rows.some((item) => toNumber(item.currentStock) > 0)
  const hasNet = rows.some((item) => toNumber(item.net) !== 0)
  const hasData = rows.some((item) => item.inbound > 0 || item.outbound > 0 || toNumber(item.currentStock) > 0 || toNumber(item.net) !== 0)
  const legendData = ['入库数量', '出库数量', '净变化', ...(hasStock ? ['当前库存数量'] : [])]
  instance.setOption({
    color: hasStock ? ['#1677ff', '#52c41a', '#f59e0b', '#13c2c2'] : ['#1677ff', '#52c41a', '#f59e0b'],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => `${item.marker}${item.seriesName}: ${item.value}`)
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { data: legendData, bottom: 0 },
    grid: { left: '3%', right: hasStock ? '8%' : '4%', bottom: '14%', containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item[labelKey]),
      axisLine: { lineStyle: { color: '#d9d9d9' } },
      axisLabel: { color: '#666', interval: 0, rotate: rows.length > 5 ? 20 : 0 }
    },
    yAxis: hasStock
      ? [
          {
            type: 'value',
            name: '出入库数量',
            minInterval: 1,
            splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
          },
          {
            type: 'value',
            name: '库存数量',
            minInterval: 1,
            axisLabel: { formatter: '{value}' },
            splitLine: { show: false }
          }
        ]
      : {
          type: 'value',
          minInterval: 1,
          splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
        },
    series: [
      { name: '入库数量', type: 'bar', barWidth: '30%', data: rows.map((item) => item.inbound) },
      { name: '出库数量', type: 'bar', barWidth: '30%', data: rows.map((item) => item.outbound) },
      {
        name: '净变化',
        type: 'line',
        data: rows.map((item) => toNumber(item.net)),
        smooth: true,
        symbolSize: hasNet ? 7 : 0,
        lineStyle: { width: 2 }
      },
      ...(hasStock
        ? [{
            name: '当前库存数量',
            type: 'line',
            yAxisIndex: 1,
            data: rows.map((item) => toNumber(item.currentStock)),
            smooth: true,
            symbolSize: 8,
            lineStyle: { width: 2 }
          }]
        : [])
    ],
    graphic: hasData ? [] : emptyGraphic(emptyText)
  }, true)
  return instance
}

function renderTrendChart() {
  trendChartInstance = renderFlowBarChart(
    trendChartInstance,
    trendChart,
    trendData.value,
    'date',
    '当前日期范围内暂无确认出入库数据'
  )
}

function renderWarehouseChart() {
  warehouseChartInstance = renderFlowBarChart(
    warehouseChartInstance,
    warehouseChart,
    warehouseData.value,
    'warehouseName',
    '当前日期范围内暂无仓库出入库数据'
  )
}

function renderProductChart() {
  productChartInstance = renderFlowBarChart(
    productChartInstance,
    productChart,
    productData.value.slice(0, 12),
    'productName',
    '当前日期范围内暂无商品进出库数据'
  )
}

function renderCategoryChart() {
  if (!categoryChart.value) return
  if (!categoryChartInstance) categoryChartInstance = echarts.init(categoryChart.value)
  const totalStock = categorySummary.value.totalStock
  const hasData = categoryData.value.some((item) => item.stock > 0)
  categoryChartInstance.setOption({
    color: ['#1677ff', '#f59e0b'],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const value = item.seriesName === '占比' ? `${item.value}%` : item.value
          return `${item.marker}${item.seriesName}: ${value}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { data: ['库存数量', '占比'], bottom: 0 },
    grid: { left: '3%', right: '8%', bottom: '14%', containLabel: true },
    xAxis: {
      type: 'category',
      data: categoryData.value.map((item) => item.category),
      axisLine: { lineStyle: { color: '#d9d9d9' } },
      axisLabel: { color: '#666', interval: 0, rotate: categoryData.value.length > 5 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        name: '库存数量',
        minInterval: 1,
        splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
      },
      {
        type: 'value',
        name: '占比',
        min: 0,
        max: 100,
        axisLabel: { formatter: '{value}%' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '库存数量',
        type: 'bar',
        barWidth: '40%',
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: categoryData.value.map((item) => item.stock)
      },
      {
        name: '占比',
        type: 'line',
        yAxisIndex: 1,
        data: categoryData.value.map((item) => totalStock ? Number(((item.stock / totalStock) * 100).toFixed(1)) : 0),
        smooth: true,
        symbolSize: 8,
        lineStyle: { width: 2 }
      }
    ],
    graphic: hasData ? [] : emptyGraphic('暂无库存数据')
  }, true)
}

function renderSupplierChart() {
  if (!supplierChart.value) return
  if (!supplierChartInstance) supplierChartInstance = echarts.init(supplierChart.value)
  const hasData = supplierData.value.some((item) => item.totalAmount > 0)
  const hasOrderCount = supplierData.value.some((item) => item.orderCount > 0)
  supplierChartInstance.setOption({
    color: hasOrderCount ? ['#1677ff', '#f59e0b'] : ['#1677ff'],
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const value = item.seriesName === '采购金额' ? formatCurrency(item.value) : `${item.value}单`
          return `${item.marker}${item.seriesName}: ${value}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { data: hasOrderCount ? ['采购金额', '采购单数'] : ['采购金额'], bottom: 0 },
    grid: { left: '3%', right: hasOrderCount ? '8%' : '4%', bottom: '14%', containLabel: true },
    xAxis: {
      type: 'category',
      data: supplierData.value.map((item) => item.supplierName),
      axisLabel: { color: '#666', interval: 0, rotate: 24 }
    },
    yAxis: hasOrderCount
      ? [
          {
            type: 'value',
            name: '采购金额',
            splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
          },
          {
            type: 'value',
            name: '采购单数',
            minInterval: 1,
            axisLabel: { formatter: '{value}单' },
            splitLine: { show: false }
          }
        ]
      : {
          type: 'value',
          splitLine: { lineStyle: { type: 'dashed', color: '#eee' } }
        },
    series: [
      {
        name: '采购金额',
        type: 'bar',
        barWidth: '40%',
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: supplierData.value.map((item) => item.totalAmount)
      },
      ...(hasOrderCount
        ? [{
            name: '采购单数',
            type: 'line',
            yAxisIndex: 1,
            data: supplierData.value.map((item) => item.orderCount),
            smooth: true,
            symbolSize: 8,
            lineStyle: { width: 2 }
          }]
        : [])
    ],
    graphic: hasData ? [] : emptyGraphic('暂无已审核采购交易数据')
  }, true)
}

async function renderChartSafely(renderFn, message) {
  try {
    await nextTick()
    renderFn()
  } catch (error) {
    console.error(message, error)
    ElMessage.error(message)
  }
}

async function loadTrendData() {
  loading.trend = true
  try {
    trendData.value = normalizeTrendData(await getTrendData(dateRange[0], dateRange[1]))
    await renderChartSafely(renderTrendChart, '出入库趋势图表渲染失败')
    loadReportsAi()
  } catch (error) {
    console.error('获取出入库趋势数据失败', error)
    ElMessage.error('获取出入库趋势数据失败')
  } finally {
    loading.trend = false
  }
}

async function loadWarehouseData() {
  loading.warehouse = true
  try {
    warehouseData.value = normalizeWarehouseData(await getWarehouseFlowData(dateRange[0], dateRange[1]))
    await renderChartSafely(renderWarehouseChart, '仓库出入库图表渲染失败')
    loadReportsAi()
  } catch (error) {
    console.error('获取仓库出入库数据失败', error)
    ElMessage.error('获取仓库出入库数据失败')
  } finally {
    loading.warehouse = false
  }
}

async function loadProductData() {
  loading.product = true
  try {
    productData.value = normalizeProductData(await getProductFlowData(dateRange[0], dateRange[1]))
    await renderChartSafely(renderProductChart, '商品进出库图表渲染失败')
    loadReportsAi()
  } catch (error) {
    console.error('获取商品进出库数据失败', error)
    ElMessage.error('获取商品进出库数据失败')
  } finally {
    loading.product = false
  }
}

async function loadCategoryData() {
  loading.category = true
  try {
    categoryData.value = normalizeCategoryData(await getCategoryData())
    await renderChartSafely(renderCategoryChart, '库存结构图表渲染失败')
    loadReportsAi()
  } catch (error) {
    console.error('获取库存结构数据失败', error)
    ElMessage.error('获取库存结构数据失败')
  } finally {
    loading.category = false
  }
}

async function loadSupplierData() {
  loading.supplier = true
  try {
    supplierData.value = normalizeSupplierData(await getSupplierData())
    await renderChartSafely(renderSupplierChart, '供应商采购图表渲染失败')
    loadReportsAi()
  } catch (error) {
    console.error('获取供应商采购数据失败', error)
    ElMessage.error('获取供应商采购数据失败')
  } finally {
    loading.supplier = false
  }
}

watch(activeTab, async (newTab) => {
  await nextTick()
  if (newTab === 'trend') {
    if (trendData.value.length === 0) loadTrendData()
    else await renderChartSafely(renderTrendChart, '出入库趋势图表渲染失败')
  } else if (newTab === 'warehouse') {
    if (warehouseData.value.length === 0) loadWarehouseData()
    else await renderChartSafely(renderWarehouseChart, '仓库出入库图表渲染失败')
  } else if (newTab === 'product') {
    if (productData.value.length === 0) loadProductData()
    else await renderChartSafely(renderProductChart, '商品进出库图表渲染失败')
  } else if (newTab === 'category') {
    if (categoryData.value.length === 0) loadCategoryData()
    else await renderChartSafely(renderCategoryChart, '库存结构图表渲染失败')
  } else if (newTab === 'supplier') {
    if (supplierData.value.length === 0) loadSupplierData()
    else await renderChartSafely(renderSupplierChart, '供应商采购图表渲染失败')
  }
  loadReportsAi()
})

function handleResize() {
  trendChartInstance?.resize()
  warehouseChartInstance?.resize()
  productChartInstance?.resize()
  categoryChartInstance?.resize()
  supplierChartInstance?.resize()
}

onMounted(async () => {
  await loadDefaultReportRangeDays()
  loadTrendData()
  loadReportsAi()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  trendChartInstance?.dispose()
  warehouseChartInstance?.dispose()
  productChartInstance?.dispose()
  categoryChartInstance?.dispose()
  supplierChartInstance?.dispose()
  window.removeEventListener('resize', handleResize)
})
</script>

<style scoped>
.page-container {
  padding: 20px;
  background-color: #f0f2f5;
  min-height: calc(100vh - 60px);
}

.content-card {
  border: none;
  border-radius: 8px;
  min-height: 650px;
}

.report-scope-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
  padding: 14px 16px;
  border: 1px solid #d9ecff;
  border-radius: 8px;
  background: #f8fbff;
}

.scope-title {
  color: #102033;
  font-size: 16px;
  font-weight: 700;
}

.scope-desc {
  margin-top: 4px;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.5;
}

.table-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin: 2px 0 16px;
  padding: 14px 16px;
  border: 1px solid #e5eaf3;
  border-radius: 8px;
  background: #f8fbff;
}

.left-tools,
.right-tools {
  display: flex;
  align-items: center;
}

.right-tools {
  gap: 12px;
}

.section-heading {
  display: flex;
  align-items: center;
  min-width: 0;
  gap: 10px;
}

.heading-accent {
  width: 4px;
  height: 22px;
  border-radius: 999px;
  background: #1677ff;
  box-shadow: 0 0 0 4px rgba(22, 119, 255, 0.08);
}

.heading-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.date-range {
  width: 280px;
}

.tab-title {
  color: #1f2d3d;
  font-size: 16px;
  font-weight: 700;
  line-height: 24px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.metric-grid.two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.metric-item {
  min-height: 78px;
  padding: 16px 18px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
}

.metric-label {
  display: block;
  margin-bottom: 8px;
  color: #8c8c8c;
  font-size: 13px;
}

.metric-item strong {
  color: #1f2d3d;
  font-size: 22px;
  font-weight: 700;
}

.metric-item strong.positive,
.positive {
  color: #52c41a;
}

.metric-item strong.negative,
.negative {
  color: #f5222d;
}

.chart-table-panel {
  display: grid;
  grid-template-columns: minmax(420px, 1.25fr) minmax(360px, 0.75fr);
  gap: 14px;
  margin-bottom: 18px;
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
}

.chart-panel {
  min-width: 0;
  height: 360px;
}

.chart-box {
  width: 100%;
  height: 100%;
}

.report-table {
  min-width: 0;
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

@media (max-width: 900px) {
  .table-toolbar {
    align-items: flex-start;
    flex-direction: column;
    gap: 14px;
  }

  .right-tools {
    width: 100%;
    flex-wrap: wrap;
  }

  .report-scope-bar {
    align-items: flex-start;
    flex-direction: column;
  }

  .metric-grid,
  .metric-grid.two {
    grid-template-columns: 1fr;
  }

  .chart-table-panel {
    grid-template-columns: 1fr;
  }

  .date-range {
    width: 240px;
  }
}
</style>

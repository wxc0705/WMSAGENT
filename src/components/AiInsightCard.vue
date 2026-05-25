<template>
  <el-card shadow="never" class="ai-insight-card">
    <div class="ai-card-head">
      <div class="ai-title-wrap">
        <span class="ai-icon">
          <el-icon>
            <MagicStick />
          </el-icon>
        </span>
        <div>
          <h3>{{ displayTitle }}</h3>
          <p v-if="description">{{ description }}</p>
        </div>
      </div>
      <div class="ai-actions">
        <el-tag v-if="cacheLabel" type="info" effect="plain">{{ cacheLabel }}</el-tag>
        <el-button link type="primary" :icon="RefreshRight" :loading="loading" @click="$emit('refresh')">
          刷新
        </el-button>
        <el-button type="primary" plain :icon="ArrowRight" @click="drawerVisible = true">
          查看详情
        </el-button>
      </div>
    </div>

    <el-skeleton v-if="loading && !hasContent" :rows="2" animated />

    <el-alert v-else-if="error" type="error" :title="error" show-icon :closable="false" />

    <div v-else-if="hasContent" class="ai-content">
      <div v-if="metrics.length" class="ai-metrics">
        <div v-for="item in metrics.slice(0, 4)" :key="item.key || item.label" class="ai-metric">
          <span>{{ item.label || item.key }}</span>
          <strong>{{ formatValue(item.value) }}</strong>
        </div>
      </div>

      <div class="ai-table-grid">
        <section class="ai-table-panel">
          <div class="ai-table-head">
            <strong>{{ tableTitle }}</strong>
            <span>{{ primaryRows.length }} 条</span>
          </div>
          <el-table v-if="primaryRows.length" :data="primaryRows" size="small" border>
            <el-table-column label="级别" width="92">
              <template #default="{ row }">
                <el-tag size="small" effect="plain" :type="tagType(row.level || row.type)">
                  {{ levelText(row.level || row.type) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="业务项" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ rowTitle(row) }}</template>
            </el-table-column>
            <el-table-column v-if="primarySubjectTitle" :label="primarySubjectTitle" min-width="170"
              show-overflow-tooltip>
              <template #default="{ row }">{{ rowSubject(row) }}</template>
            </el-table-column>
            <el-table-column label="说明" min-width="240" show-overflow-tooltip>
              <template #default="{ row }">{{ rowContent(row) }}</template>
            </el-table-column>
            <el-table-column label="处理" width="78" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="handleRowAction(row, 'view')">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else :description="`暂无${tableTitle}`" :image-size="58" />
        </section>

        <section class="ai-table-panel">
          <div class="ai-table-head">
            <strong>{{ adviceTitle }}</strong>
            <span>{{ adviceRows.length }} 条</span>
          </div>
          <el-table v-if="adviceRows.length" :data="adviceRows" size="small" border>
            <el-table-column label="建议动作" min-width="190" show-overflow-tooltip>
              <template #default="{ row }">{{ row.title || row.action || rowTitle(row) }}</template>
            </el-table-column>
            <el-table-column label="依据" min-width="240" show-overflow-tooltip>
              <template #default="{ row }">{{ row.content || row.reason || row.description || rowContent(row)
                }}</template>
            </el-table-column>
            <el-table-column label="去处理" width="78" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="handleRowAction(row, 'handle')">处理</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else :description="`暂无${adviceTitle}`" :image-size="58" />
        </section>

        <section v-if="extraTitle || extraRows.length" class="ai-table-panel ai-table-panel-wide">
          <div class="ai-table-head">
            <strong>{{ extraTitle || '扩展明细' }}</strong>
            <span>{{ extraRows.length }} 条</span>
          </div>
          <el-table v-if="extraRows.length" :data="extraRows" size="small" border>
            <el-table-column label="业务项" min-width="170" show-overflow-tooltip>
              <template #default="{ row }">{{ rowTitle(row) }}</template>
            </el-table-column>
            <el-table-column label="说明" min-width="280" show-overflow-tooltip>
              <template #default="{ row }">{{ rowContent(row) }}</template>
            </el-table-column>
            <el-table-column label="查看" width="78" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="handleRowAction(row, 'view')">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else :description="`暂无${extraTitle || '扩展明细'}`" :image-size="58" />
        </section>
      </div>
    </div>

    <el-empty v-else description="暂无 AI 分析结果" :image-size="70" />

    <Teleport to="body">
      <Transition name="ai-analysis-drawer">
        <div v-if="drawerVisible" class="ai-drawer-mask" @click.self="drawerVisible = false">
          <aside class="ai-drawer" role="dialog" aria-modal="true" :aria-label="`${displayTitle}详情`">
            <div class="ai-drawer-layout">
              <div class="ai-drawer-head">
                <div>
                  <h3>{{ displayTitle }}</h3>
                  <p>查看完整分析、判断依据和下一步动作</p>
                </div>
                <div class="ai-drawer-actions">
                  <el-button type="primary" :icon="RefreshRight" :loading="loading" @click="$emit('refresh')">
                    刷新分析
                  </el-button>
                  <el-button circle plain :icon="Close" @click="drawerVisible = false" />
                </div>
              </div>

              <section class="ai-analysis-panel">
                <el-skeleton v-if="loading && !analysisText" :rows="8" animated />
                <el-alert v-else-if="error" type="error" :title="error" show-icon :closable="false" />
                <AiMarkdown v-else-if="analysisText" class="ai-analysis-text" :content="analysisText" />
                <el-empty v-else description="暂无 AI 分析" :image-size="80" />
              </section>
            </div>
          </aside>
        </div>
      </Transition>
    </Teleport>
  </el-card>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, Close, MagicStick, RefreshRight } from '@element-plus/icons-vue'
import AiMarkdown from './AiMarkdown.vue'
import { readField } from '../utils/fieldAlias.js'

const props = defineProps({
  title: { type: String, default: '' },
  description: { type: String, default: '' },
  data: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  cacheLabel: { type: String, default: '' },
  tableTitle: { type: String, default: '异常提醒' },
  adviceTitle: { type: String, default: '异常建议' },
  primarySource: { type: String, default: 'auto' },
  primarySubjectTitle: { type: String, default: '' },
  extraTitle: { type: String, default: '' },
  extraSource: { type: String, default: '' },
  routeFallback: { type: String, default: '' },
  preferAction: { type: Boolean, default: false }
})

const emit = defineEmits(['refresh', 'action'])

const router = useRouter()
const drawerVisible = ref(false)

const displayTitle = computed(() => props.data?.title || props.title || 'AI 分析')
const metrics = computed(() => Array.isArray(props.data?.metrics) ? props.data.metrics : [])
const analysisText = computed(() => props.data?.summary || '')

const primaryRows = computed(() => sourceRows(props.primarySource))
const extraRows = computed(() => props.extraSource ? sourceRows(props.extraSource) : [])
const adviceRows = computed(() => {
  const rows = sourceRows('advice')
  if (rows.length) return rows.map(normalizeAdviceRow)
  return primaryRows.value.map(buildAdviceFromRow)
})
const hasContent = computed(() => Boolean(
  analysisText.value
  || metrics.value.length
  || primaryRows.value.length
  || adviceRows.value.length
  || extraRows.value.length
))

const sourceRows = (source) => {
  const data = props.data || {}
  const sourceMap = {
    alerts: data.alerts,
    risks: data.risks,
    suggestions: data.suggestions,
    items: data.items,
    hotProducts: data.hotProducts,
    transferSources: data.transferSources,
    lowStock: data.lowStock,
    salesRisks: data.salesRisks,
    lockedRisks: data.lockedRisks,
    trend: data.trend,
    warehouseFlow: data.warehouseFlow,
    productFlow: data.productFlow,
    advice: data.advices || data.recommendedActions || data.actions || data.recommendations
  }
  if (source !== 'auto') {
    return normalizeRows(sourceMap[source] || data[source])
  }
  return normalizeRows(data.alerts || data.risks || data.suggestions || data.items)
}

const normalizeRows = (rows) => Array.isArray(rows) ? rows : []

const formatValue = (value) => {
  if (value === null || value === undefined || value === '') return '-'
  if (typeof value === 'number') return value.toLocaleString('zh-CN')
  return value
}

const tagType = (level) => {
  const normalized = String(level || '').toLowerCase()
  if (['danger', 'error', 'high'].includes(normalized)) return 'danger'
  if (['warning', 'warn', 'medium'].includes(normalized)) return 'warning'
  if (['success', 'low'].includes(normalized)) return 'success'
  return 'info'
}

const levelText = (level) => {
  const normalized = String(level || '').toLowerCase()
  if (['danger', 'error', 'high'].includes(normalized)) return '高风险'
  if (['warning', 'warn', 'medium'].includes(normalized)) return '关注'
  if (['success', 'low'].includes(normalized)) return '正常'
  return '提示'
}

const rowTitle = (row) => {
  return readField(row, [
    'title',
    'subject',
    'productName',
    'product_name',
    'skuCode',
    'sku_code',
    'orderNo',
    'warehouseName',
    'warehouse_name',
    'name'
  ], '-')
}

const rowSubject = (row) => {
  return readField(row, ['subject'], '')
    || productLabel(row)
    || readField(row, ['warehouseName', 'warehouse_name'], '-')
}

const productLabel = (row) => {
  const name = readField(row, ['productName', 'product_name'], '')
  const sku = readField(row, ['skuCode', 'sku_code'], '')
  if (name && sku) return `${name} / ${sku}`
  return name || sku || ''
}

const rowContent = (row) => {
  return row?.content
    || row?.reason
    || row?.message
    || row?.description
    || row?.remark
    || row?.suggestion
    || buildDataDescription(row)
}

const buildDataDescription = (row) => {
  if (!row) return '-'
  const parts = []
  pushNumber(parts, readField(row, ['availableNum', 'available_num']), '可用')
  pushNumber(parts, readField(row, ['stockNum', 'stock_num']), '库存')
  pushNumber(parts, readField(row, ['safeStock', 'safe_stock']), '安全库存')
  pushNumber(parts, readField(row, ['lockedNum', 'locked_num']), '锁定')
  pushNumber(parts, readField(row, ['shortageNum', 'shortage_num']), '缺口')
  pushNumber(parts, readField(row, ['orderQuantity', 'order_quantity']), '订单数')
  pushNumber(parts, readField(row, ['shippedQuantity', 'shipped_quantity']), '已出库')
  pushNumber(parts, readField(row, ['needNum', 'need_num']), '待出库')
  pushNumber(parts, readField(row, ['sales7d', 'sales_7d']), '近7天销量')
  pushNumber(parts, readField(row, ['sales30d', 'sales_30d']), '近30天销量')
  pushNumber(parts, row.inbound, '入库数量')
  pushNumber(parts, row.outbound, '出库数量')
  pushNumber(parts, readField(row, ['netChange', 'net']), '净变化')
  pushNumber(parts, readField(row, ['purchaseAmount', 'purchase_amount']), '采购金额')
  pushNumber(parts, readField(row, ['salesAmount', 'sales_amount']), '销售金额')
  pushNumber(parts, readField(row, ['suggestedQty', 'suggestedPurchaseQty', 'suggested_qty', 'suggested_purchase_qty']), '建议数量')
  return parts.length ? parts.join('，') : '-'
}

const pushNumber = (parts, value, label) => {
  if (value !== null && value !== undefined && value !== '') {
    parts.push(`${label} ${value}`)
  }
}

const normalizeAdviceRow = (item) => {
  if (typeof item === 'string') {
    return { title: item, content: '来自 AI 分析建议', route: props.routeFallback }
  }
  return {
    title: item?.title || item?.action || item?.suggestion || item?.name || '处理业务提醒',
    content: item?.content || item?.reason || item?.description || item?.message || rowContent(item),
    route: item?.route || props.routeFallback,
    source: item
  }
}

const buildAdviceFromRow = (row) => ({
  title: adviceTitleFromRow(row),
  content: rowContent(row),
  route: row?.route || props.routeFallback,
  source: row
})

const adviceTitleFromRow = (row) => {
  const text = `${row?.title || ''} ${row?.content || ''} ${row?.reason || ''}`
  if (text.includes('低库存') || text.includes('安全库存') || props.tableTitle.includes('补货')) {
    return '复核库存并安排补货'
  }
  if (text.includes('出库') || text.includes('缺口') || props.tableTitle.includes('风险')) {
    return '核对库存缺口并协调调拨'
  }
  if (text.includes('锁定')) {
    return '核对锁定库存并释放异常占用'
  }
  if (text.includes('报表') || props.tableTitle.includes('经营')) {
    return '结合报表数据复盘业务变化'
  }
  return '根据提醒安排处理'
}

const handleRowAction = (row, actionType = 'view') => {
  if (props.preferAction) {
    emit('action', row?.source || row, actionType, row)
    return
  }
  const route = row?.route || props.routeFallback
  if (route) {
    router.push(route)
    return
  }
  emit('action', row?.source || row, actionType, row)
}
</script>

<style scoped>
.ai-insight-card {
  margin-bottom: 16px;
  border: 1px solid #dbeafe;
  border-radius: 8px;
  background: #fff;
}

.ai-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.ai-title-wrap {
  min-width: 0;
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.ai-icon {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  background: #eef6ff;
  color: #1677ff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex: 0 0 auto;
}

.ai-title-wrap h3,
.ai-drawer-head h3 {
  margin: 0 0 4px;
  color: #102033;
  font-size: 16px;
  line-height: 1.3;
}

.ai-title-wrap p,
.ai-drawer-head p {
  margin: 0;
  color: #7b8794;
  font-size: 13px;
}

.ai-actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.ai-content {
  border: 1px solid #edf2f7;
  border-radius: 8px;
  background: #f8fbff;
  display: grid;
  gap: 14px;
  padding: 14px;
}

.ai-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.ai-metric {
  min-width: 0;
  padding: 9px 10px;
  border: 1px solid #edf2f7;
  border-radius: 8px;
  background: #fff;
}

.ai-metric span {
  display: block;
  color: #8a96a3;
  font-size: 12px;
}

.ai-metric strong {
  display: block;
  margin-top: 4px;
  color: #1677ff;
  font-size: 17px;
  line-height: 1.2;
}

.ai-table-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 12px;
}

.ai-table-panel {
  min-width: 0;
  padding: 12px;
  border: 1px solid #edf2f7;
  border-radius: 8px;
  background: #fff;
}

.ai-table-panel-wide {
  grid-column: 1 / -1;
}

.ai-table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.ai-table-head strong {
  color: #102033;
  font-size: 14px;
}

.ai-table-head span {
  color: #8a96a3;
  font-size: 13px;
}

.ai-table-panel :deep(.el-table) {
  --el-table-header-bg-color: #f8fafc;
  font-size: 13px;
}

.ai-drawer-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  justify-content: flex-end;
  background: rgba(15, 23, 42, .28);
}

.ai-drawer {
  width: min(560px, 92vw);
  height: 100%;
  overflow-y: auto;
  background: #f5f7fa;
  box-shadow: -16px 0 36px rgba(15, 23, 42, .18);
}

.ai-drawer-layout {
  min-height: 100%;
  padding: 18px;
}

.ai-drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.ai-drawer-actions {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.ai-analysis-panel {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
  padding: 20px;
}

.ai-analysis-text {
  max-width: 100%;
}

.ai-analysis-drawer-enter-active,
.ai-analysis-drawer-leave-active {
  transition: opacity .18s ease;
}

.ai-analysis-drawer-enter-active .ai-drawer,
.ai-analysis-drawer-leave-active .ai-drawer {
  transition: transform .22s ease;
}

.ai-analysis-drawer-enter-from,
.ai-analysis-drawer-leave-to {
  opacity: 0;
}

.ai-analysis-drawer-enter-from .ai-drawer,
.ai-analysis-drawer-leave-to .ai-drawer {
  transform: translateX(100%);
}

@media (max-width: 1100px) {
  .ai-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .ai-table-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {

  .ai-card-head,
  .ai-drawer-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .ai-actions,
  .ai-drawer-actions {
    width: 100%;
    justify-content: flex-start;
  }

  .ai-metrics {
    grid-template-columns: 1fr;
  }
}
</style>

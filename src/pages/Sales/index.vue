<template>
  <div class="sales-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="销售单列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">销售单总数</div>
              <div class="stat-value">{{ salesStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">待审核</div>
              <div class="stat-value">{{ salesStats.pending }}</div>
              <div class="stat-desc">管理员待审核</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">已申请出库</div>
              <div class="stat-value">{{ salesStats.outApplied }}</div>
              <div class="stat-desc">等待仓库确认</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">销售金额</div>
              <div class="stat-value">{{ formatCurrency(salesStats.amount) }}</div>
              <div class="stat-desc">销售单真实金额</div>
            </div>
          </div>

          <AiInsightCard
            title="AI 出库风险提示"
            description="检查待出库销售单的目标仓库存缺口和可调拨来源"
            :data="salesAi"
            :loading="salesAiLoading"
            :error="salesAiError"
            :cache-label="salesAiCacheLabel"
            table-title="出库风险"
            advice-title="处理建议"
            primary-source="risks"
            primary-subject-title="商品/单据"
            extra-title="可调拨库存来源"
            extra-source="transferSources"
            route-fallback="/sales"
            @refresh="refreshSalesAi"
          />

          <div class="table-toolbar">
            <div class="left-tools">
              <el-radio-group v-model="query.statusTab" @change="handleImmediateSearch" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="PENDING">待审核</el-radio-button>
                <el-radio-button value="APPROVED">已审核</el-radio-button>
                <el-radio-button value="REJECTED">已驳回</el-radio-button>
                <el-radio-button value="FINISHED">已完成</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索销售单号/客户/仓库/备注"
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
              <el-button @click="loadOrders">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="openCreate" v-if="hasPermission('sales:add')">
                <el-icon><Plus /></el-icon>
                新增销售单
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.outStatus" placeholder="出库状态" clearable>
              <el-option v-for="item in outStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-select v-model="query.customerId" placeholder="客户" filterable clearable>
              <el-option v-for="item in customers" :key="item.id" :label="item.customerName" :value="item.id" />
            </el-select>
            <el-select v-model="query.warehouseId" placeholder="出库仓库" filterable clearable>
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
            <el-table-column prop="orderNo" label="销售单号" min-width="150" />
            <el-table-column label="客户" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.customerName || customerName(row.customerId) }}</template>
            </el-table-column>
            <el-table-column label="出库仓库" min-width="130" show-overflow-tooltip>
              <template #default="{ row }">{{ row.warehouseName || warehouseName(row.warehouseId) }}</template>
            </el-table-column>
            <el-table-column prop="totalQuantity" label="销售数量" width="90" align="right" />
            <el-table-column prop="shippedQuantity" label="已出库数量" width="100" align="right" />
            <el-table-column prop="totalAmount" label="销售金额" width="120" align="right">
              <template #default="{ row }">{{ formatCurrency(row.totalAmount) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="审批状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="outStatus" label="出库状态" width="110" align="center">
              <template #default="{ row }">
                <el-tag :type="outStatusType(row)" size="small" effect="plain">{{ outStatusText(row) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="审核时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.auditTime) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="操作" width="230" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)" v-if="hasPermission('sales:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="openEdit(row)" v-if="canEdit(row)">
                  编辑
                </el-button>
                <el-button link type="success" size="small" @click="openAudit(row)" v-if="canAudit(row)">
                  审核
                </el-button>
                <el-button link type="primary" size="small" @click="openOutbound(row)" v-if="canApplyOutbound(row)">
                  出库
                </el-button>
                <el-dropdown v-if="canDelete(row)" @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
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

        <el-tab-pane label="销售履约分析" name="analysis" v-if="hasPermission('sales:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>可申请出库</span>
              <strong>{{ salesStats.readyOutbound }}</strong>
            </div>
            <div class="summary-item">
              <span>部分出库</span>
              <strong>{{ salesStats.partOut }}</strong>
            </div>
            <div class="summary-item">
              <span>全部出库</span>
              <strong>{{ salesStats.allOut }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">客户销售金额排行</div>
              <div ref="customerChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">销售状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('sales:view')"
      type="sales"
      filename="销售单列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新增销售单' : '编辑销售单'" width="980px" destroy-on-close>
      <el-form :model="form" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="销售单号">
              <el-input v-model="form.orderNo" placeholder="留空自动生成" :disabled="formMode === 'edit'" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="客户" required>
              <el-select v-model="form.customerId" filterable placeholder="选择客户" style="width: 100%">
                <el-option v-for="item in activeCustomers" :key="item.id" :label="item.customerName" :value="item.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="出库仓库" required>
              <el-select v-model="form.warehouseId" filterable placeholder="选择仓库" style="width: 100%">
                <el-option v-for="item in activeWarehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" placeholder="销售用途、客户要求或交付说明" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <div class="section-title">销售明细</div>
      <el-table :data="formItems" border>
        <el-table-column label="商品" min-width="240">
          <template #default="{ row }">
            <el-select v-model="row.productId" filterable placeholder="选择商品" style="width: 100%" @change="fillProduct(row)">
              <el-option
                v-for="item in activeProducts"
                :key="item.id"
                :label="`${item.skuCode} / ${item.productName}`"
                :value="item.id"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="130">
          <template #default="{ row }">
            <el-input-number v-model="row.quantity" :min="1" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="单价" width="150">
          <template #default="{ row }">
            <el-input-number v-model="row.unitPrice" :min="0" :precision="2" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="小计" width="130" align="right">
          <template #default="{ row }">{{ formatCurrency((row.quantity || 0) * (row.unitPrice || 0)) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" @click="removeFormItem($index)" :disabled="formItems.length === 1">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="form-line-footer">
        <el-button :icon="Plus" @click="addItem">添加明细</el-button>
        <span class="total-amount">销售合计：{{ formatCurrency(formTotal) }}</span>
      </div>

      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm" :loading="submitLoading">
          {{ formMode === 'add' ? '保存' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="销售单详情" width="920px">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="销售单号">{{ detail.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="客户">{{ detail.customerName || customerName(detail.customerId) }}</el-descriptions-item>
        <el-descriptions-item label="出库仓库">{{ detail.warehouseName || warehouseName(detail.warehouseId) }}</el-descriptions-item>
        <el-descriptions-item label="审批状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="出库状态">{{ outStatusText(detail) }}</el-descriptions-item>
        <el-descriptions-item label="总金额">{{ formatCurrency(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ formatDateTime(detail.auditTime) }}</el-descriptions-item>
        <el-descriptions-item label="审核意见">{{ detail.auditRemark || '-' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="3">{{ detail.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div class="section-title">销售明细</div>
      <el-table :data="detailItems" border stripe>
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="spec" label="规格" min-width="120" />
        <el-table-column prop="quantity" label="销售数量" width="90" align="right" />
        <el-table-column prop="shippedQty" label="已出库数量" width="100" align="right" />
        <el-table-column prop="unitPrice" label="单价" width="100" align="right">
          <template #default="{ row }">{{ formatCurrency(row.unitPrice) }}</template>
        </el-table-column>
        <el-table-column prop="subtotal" label="小计" width="120" align="right">
          <template #default="{ row }">{{ formatCurrency(row.subtotal) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="auditVisible" title="销售审核" width="520px">
      <el-form label-width="86px">
        <el-form-item label="审核结果">
          <el-radio-group v-model="auditForm.status">
            <el-radio value="APPROVED">通过</el-radio>
            <el-radio value="REJECTED">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见">
          <el-input v-model="auditForm.auditRemark" type="textarea" :rows="4" placeholder="填写审核意见" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="auditVisible = false">取消</el-button>
        <el-button :type="auditForm.status === 'APPROVED' ? 'success' : 'danger'" @click="submitAudit">确认</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="outboundVisible" title="申请销售出库" width="920px">
      <el-alert
        type="info"
        :closable="false"
        title="目标仓库有库存时可生成出库单；库存不足时先申请库存调拨，管理员确认调拨方案后由仓库执行，再继续出库。"
      />
      <el-alert
        v-if="transferRequiredItems.length && !hasActiveTransferRequest"
        class="outbound-transfer-alert"
        type="warning"
        :closable="false"
        show-icon
        title="当前出库仓库库存不足，请先发起库存调拨申请。"
      />
      <el-alert
        v-if="transferRequiredItems.length && hasActiveTransferRequest"
        class="outbound-transfer-alert"
        type="info"
        :closable="false"
        show-icon
        :title="`已申请库存调拨${selectedOrder?.transferNo ? `（${selectedOrder.transferNo}）` : ''}，请等待管理员确认或仓库执行。`"
      />
      <div class="section-title">出库明细</div>
      <el-table :data="outboundItems" border>
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="quantity" label="销售数量" width="90" align="right" />
        <el-table-column prop="shippedQty" label="已出库数量" width="100" align="right" />
        <el-table-column label="目标仓可用" width="110" align="right">
          <template #default="{ row }">{{ outboundAvailableQty(row) }}</template>
        </el-table-column>
        <el-table-column label="本次出库" width="140">
          <template #default="{ row }">
            <el-input-number v-model="row.outQty" :min="0" :max="remainingQty(row)" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="出库库位" min-width="220">
          <template #default="{ row }">
            <el-select
              v-model="row.locationId"
              placeholder="可由仓库自动分配"
              filterable
              clearable
              style="width: 100%"
              :disabled="needsTransfer(row)"
            >
              <el-option
                v-if="outboundAvailableQty(row) > 0"
                label="系统自动分配可用库位"
                :value="AUTO_ALLOCATE_VALUE"
              />
              <el-option v-for="item in row.locationOptions || []" :key="item.id" :label="outboundLocationLabel(item)" :value="item.id" />
            </el-select>
            <div v-if="needsTransfer(row)" class="row-hint" :class="{ danger: !hasActiveTransferRequest }">
              {{ transferHint(row) }}
            </div>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="outboundVisible = false">取消</el-button>
        <el-button
          v-if="transferRequiredItems.length && !hasActiveTransferRequest"
          type="warning"
          :loading="transferLoading"
          @click="submitTransferRequest"
        >
          申请库存调拨
        </el-button>
        <el-button type="primary" @click="submitOutbound" :disabled="transferRequiredItems.length > 0">生成出库单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import echarts from '../../utils/echarts.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Plus, RefreshRight, Search } from '@element-plus/icons-vue'
import { addSalesOrder, auditSalesOrder, deleteSalesOrder, getSalesOrderById, getSalesOrderList, updateSalesOrder } from '../../api/sales.js'
import { createStockOut } from '../../api/stockOut.js'
import { getCustomerList } from '../../api/customer.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { getProductList } from '../../api/product.js'
import { getLocationList } from '../../api/location.js'
import { requestSalesInventoryTransfer } from '../../api/inventoryTransfer.js'
import { getSalesAiStockRisk } from '../../api/agent.js'
import AiInsightCard from '../../components/AiInsightCard.vue'
import ExportButton from '../../components/ExportButton.vue'
import { formatDateTime } from '../../utils/date.js'
import { hasPermission } from '../../utils/permission.js'
import { useAiAnalysis } from '../../hooks/useAiAnalysis.js'
import { unwrapList, unwrapResult as unwrap } from '../../utils/apiResult.js'

const AUTO_ALLOCATE_VALUE = '__AUTO_ALLOCATE__'

const activeMainTab = ref('list')
const advancedVisible = ref(false)
const loading = ref(false)
const submitLoading = ref(false)
const transferLoading = ref(false)
const salesRows = ref([])
const customers = ref([])
const warehouses = ref([])
const products = ref([])
const locations = ref([])
const searchTimer = ref(null)
const formVisible = ref(false)
const detailVisible = ref(false)
const auditVisible = ref(false)
const outboundVisible = ref(false)
const formMode = ref('add')
const formItems = ref([])
const detailItems = ref([])
const outboundItems = ref([])
const selectedOrder = ref(null)
const customerChartRef = ref(null)
const statusChartRef = ref(null)
let customerChartInstance = null
let statusChartInstance = null

const salesAiCacheKey = 'wms:ai:sales:stock-risk:v3'
const {
  data: salesAi,
  loading: salesAiLoading,
  error: salesAiError,
  cacheLabel: salesAiCacheLabel,
  load: loadSalesAi,
  refresh: refreshSalesAi
} = useAiAnalysis(salesAiCacheKey, getSalesAiStockRisk, 'AI 出库风险提示失败')

const query = reactive({
  statusTab: 'all',
  search: '',
  outStatus: '',
  customerId: null,
  warehouseId: null,
  dateRange: []
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const form = reactive({
  id: null,
  orderNo: '',
  customerId: null,
  warehouseId: null,
  remark: ''
})

const detail = reactive({})
const auditForm = reactive({ id: null, status: 'APPROVED', auditRemark: '' })

const outStatusOptions = [
  { label: '未出库', value: 'NOT_OUT' },
  { label: '已申请库存调拨', value: 'TRANSFER_APPLIED' },
  { label: '库存调拨已完成', value: 'TRANSFER_DONE' },
  { label: '已申请出库', value: 'OUT_APPLIED' },
  { label: '部分出库', value: 'PART_OUT' },
  { label: '全部出库', value: 'ALL_OUT' }
]

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const customerMap = computed(() => Object.fromEntries(customers.value.map((item) => [item.id, item.customerName])))
const warehouseMap = computed(() => Object.fromEntries(warehouses.value.map((item) => [item.id, item.warehouseName])))
const activeCustomers = computed(() => customers.value.filter((item) => Number(item.status ?? 1) === 1))
const activeWarehouses = computed(() => warehouses.value.filter((item) => Number(item.status ?? 1) === 1))
const activeProducts = computed(() => products.value.filter((item) => Number(item.status ?? 1) === 1))

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return salesRows.value.slice(start, start + pagination.pageSize)
})

const formTotal = computed(() => {
  return formItems.value.reduce((sum, item) => sum + numberValue(item.quantity) * numberValue(item.unitPrice), 0)
})

const salesStats = computed(() => {
  const rows = salesRows.value
  return {
    total: rows.length,
    pending: rows.filter((row) => row.status === 'PENDING').length,
    outApplied: rows.filter((row) => effectiveOutStatus(row) === 'OUT_APPLIED').length,
    readyOutbound: rows.filter((row) => canApplyOutbound(row)).length,
    partOut: rows.filter((row) => row.outStatus === 'PART_OUT').length,
    allOut: rows.filter((row) => row.outStatus === 'ALL_OUT').length,
    amount: rows.reduce((sum, row) => sum + numberValue(row.totalAmount), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.outStatus,
    query.customerId ? 'customer' : '',
    query.warehouseId ? 'warehouse' : '',
    query.dateRange?.length ? 'date' : ''
  ].filter(Boolean).length
})

const transferRequiredItems = computed(() => {
  return outboundItems.value.filter((item) => needsTransfer(item))
})

const hasActiveTransferRequest = computed(() => selectedOrder.value?.transferApplyStatus === 'APPLIED')

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: query.statusTab === 'all' ? '' : query.statusTab,
    outStatus: query.outStatus,
    customerId: query.customerId,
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

async function loadOrders() {
  loading.value = true
  try {
    const result = await getSalesOrderList(buildQueryParams())
    salesRows.value = unwrapList(result)
    pagination.total = salesRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载销售单失败', error)
    salesRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [customerRes, warehouseRes, productRes] = await Promise.all([
    getCustomerList({}),
    getWarehouseList({}),
    getProductList({})
  ])
  customers.value = unwrapList(customerRes)
  warehouses.value = unwrapList(warehouseRes)
  products.value = unwrapList(productRes)
}

function handleSearch() {
  clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(handleImmediateSearch, 300)
}

function handleImmediateSearch() {
  pagination.currentPage = 1
  loadOrders()
}

function handleResetFilters() {
  Object.assign(query, {
    statusTab: 'all',
    search: '',
    outStatus: '',
    customerId: null,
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

function customerName(id) {
  return customerMap.value[id] || id || '-'
}

function warehouseName(id) {
  return warehouseMap.value[id] || id || '-'
}

function resetForm() {
  Object.assign(form, {
    id: null,
    orderNo: '',
    customerId: null,
    warehouseId: null,
    remark: ''
  })
  formItems.value = []
}

function openCreate() {
  formMode.value = 'add'
  resetForm()
  addItem()
  formVisible.value = true
}

async function openEdit(row) {
  const result = unwrap(await getSalesOrderById(row.id))
  const order = result?.order || row
  const items = result?.items || []
  formMode.value = 'edit'
  Object.assign(form, {
    id: order.id,
    orderNo: order.orderNo,
    customerId: order.customerId,
    warehouseId: order.warehouseId,
    remark: order.remark || ''
  })
  formItems.value = items.map((item) => ({
    productId: item.productId,
    quantity: numberValue(item.quantity) || 1,
    unitPrice: numberValue(item.unitPrice),
    sortNo: item.sortNo
  }))
  if (!formItems.value.length) addItem()
  formVisible.value = true
}

function addItem() {
  formItems.value.push({ productId: null, quantity: 1, unitPrice: 0 })
}

function removeFormItem(index) {
  if (formItems.value.length === 1) return
  formItems.value.splice(index, 1)
}

function fillProduct(row) {
  const product = products.value.find((item) => item.id === row.productId)
  if (product) row.unitPrice = numberValue(product.salePrice || row.unitPrice)
}

async function submitForm() {
  if (!form.customerId || !form.warehouseId || formItems.value.some((item) => !item.productId || !item.quantity)) {
    ElMessage.warning('请完整填写销售单和明细')
    return
  }
  submitLoading.value = true
  try {
    const payload = {
      order: {
        id: form.id,
        orderNo: form.orderNo,
        customerId: form.customerId,
        warehouseId: form.warehouseId,
        remark: form.remark,
        status: 'PENDING',
        outStatus: 'NOT_OUT'
      },
      items: formItems.value.map((item, index) => ({
        productId: item.productId,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        sortNo: index + 1
      }))
    }
    if (formMode.value === 'add') {
      await addSalesOrder(payload)
      ElMessage.success('销售单已创建')
    } else {
      await updateSalesOrder(payload)
      ElMessage.success('销售单已更新并回到待审核')
    }
    formVisible.value = false
    loadOrders()
  } finally {
    submitLoading.value = false
  }
}

async function openDetail(row) {
  const result = unwrap(await getSalesOrderById(row.id))
  Object.assign(detail, result?.order || row)
  detailItems.value = result?.items || []
  detailVisible.value = true
}

function openAudit(row) {
  Object.assign(auditForm, { id: row.id, status: 'APPROVED', auditRemark: '同意销售' })
  auditVisible.value = true
}

async function submitAudit() {
  await auditSalesOrder(auditForm.id, { status: auditForm.status, auditRemark: auditForm.auditRemark })
  ElMessage.success('审核完成')
  auditVisible.value = false
  loadOrders()
}

async function openOutbound(row) {
  if (!isOutboundApplyAvailable(row)) {
    ElMessage.warning('该销售单已申请出库，不能重复申请')
    return
  }
  const result = unwrap(await getSalesOrderById(row.id))
  selectedOrder.value = result?.order || row
  outboundItems.value = (result?.items || []).map((item) => ({
    ...item,
    outQty: remainingQty(item),
    locationId: null,
    locationOptions: []
  })).filter((item) => item.outQty > 0)
  const locationRes = await getLocationList(selectedOrder.value.warehouseId)
  const locationData = unwrap(locationRes)
  locations.value = Array.isArray(locationData) ? locationData : []
  outboundItems.value.forEach((item) => {
    item.locationOptions = buildOutboundLocationOptions(item.productId)
    item.locationId = outboundAvailableQty(item) > 0 ? AUTO_ALLOCATE_VALUE : null
  })
  outboundVisible.value = true
}

async function submitOutbound() {
  if (transferRequiredItems.value.length) {
    ElMessage.warning('当前仓库库存不足，请先申请库存调拨')
    return
  }
  const items = outboundItems.value
    .filter((item) => numberValue(item.outQty) > 0)
    .map((item) => ({
      sourceItemId: item.id,
      productId: item.productId,
      quantity: item.outQty,
      locationId: item.locationId === AUTO_ALLOCATE_VALUE ? null : item.locationId
    }))
  if (!items.length) {
    ElMessage.warning('请填写本次出库数量')
    return
  }
  await createStockOut({
    sourceType: 'SALES',
    sourceId: selectedOrder.value.id,
    warehouseId: selectedOrder.value.warehouseId,
    customerId: selectedOrder.value.customerId,
    remark: `销售单 ${selectedOrder.value.orderNo || selectedOrder.value.id} 出库`,
    items
  })
  ElMessage.success('出库单已生成，销售单已标记为已申请出库')
  outboundVisible.value = false
  loadOrders()
}

async function submitTransferRequest() {
  const items = transferRequiredItems.value
    .map((item) => ({
      sourceItemId: item.id,
      productId: item.productId,
      quantity: transferQty(item)
    }))
    .filter((item) => item.quantity > 0)
  if (!items.length) {
    ElMessage.warning('暂无需要调拨的明细')
    return
  }

  await ElMessageBox.confirm(
    `将为销售单 ${selectedOrder.value.orderNo || selectedOrder.value.id} 提交缺货调拨申请，管理员会收到待确认通知。`,
    '申请库存调拨',
    { type: 'warning' }
  )

  transferLoading.value = true
  try {
    await requestSalesInventoryTransfer({
      salesOrderId: selectedOrder.value.id,
      items
    })
    selectedOrder.value.transferApplyStatus = 'APPLIED'
    ElMessage.success('库存调拨申请已提交，等待管理员确认')
    loadOrders()
  } finally {
    transferLoading.value = false
  }
}

function handleMoreCommand(command, row) {
  if (command === 'delete') removeOrder(row)
}

async function removeOrder(row) {
  await ElMessageBox.confirm(`确认删除销售单 ${row.orderNo || row.id}？`, '删除确认', { type: 'warning' })
  await deleteSalesOrder(row.id)
  ElMessage.success('已删除')
  loadOrders()
}

function canEdit(row) {
  return ['PENDING', 'REJECTED'].includes(row.status)
    && isOutboundApplyAvailable(row)
    && hasPermission('sales:edit')
}

function canAudit(row) {
  return row.status === 'PENDING' && hasPermission('sales:approve')
}

function canApplyOutbound(row) {
  return row.status === 'APPROVED'
    && isOutboundApplyAvailable(row)
    && row.transferApplyStatus !== 'APPLIED'
    && hasPermission('stockOutApproval:add')
}

function canDelete(row) {
  return ['PENDING', 'REJECTED', 'CANCELLED'].includes(row.status)
    && hasPermission('sales:delete')
}

function isOutboundApplyAvailable(row) {
  const applyStatus = row.applyOutStatus || 'NOT_APPLY'
  return (!row.outStatus || row.outStatus === 'NOT_OUT')
    && applyStatus !== 'APPLIED'
}

function remainingQty(row) {
  return Math.max(0, numberValue(row.quantity) - numberValue(row.shippedQty))
}

function buildOutboundLocationOptions(productId) {
  return (locations.value || []).filter((item) => {
    return String(item.productId || '') === String(productId || '') && numberValue(item.availableNum) > 0
  })
}

function outboundAvailableQty(row) {
  return (row.locationOptions || []).reduce((sum, item) => sum + numberValue(item.availableNum), 0)
}

function transferQty(row) {
  return Math.max(0, numberValue(row.outQty) - outboundAvailableQty(row))
}

function needsTransfer(row) {
  return numberValue(row.outQty) > 0 && transferQty(row) > 0
}

function transferHint(row) {
  if (hasActiveTransferRequest.value) {
    return `已申请库存调拨，缺 ${transferQty(row)}，等待确认或执行`
  }
  return `缺 ${transferQty(row)}，需申请调拨`
}

function outboundLocationLabel(item) {
  return `${item.locationCode} / 可用 ${numberValue(item.availableNum)}`
}

function statusText(status) {
  return {
    PENDING: '待审核',
    APPROVED: '已审核',
    REJECTED: '已驳回',
    CANCELLED: '已取消',
    FINISHED: '已完成'
  }[status] || status || '-'
}

function statusType(status) {
  return {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    FINISHED: 'success',
    CANCELLED: 'info'
  }[status] || 'info'
}

function effectiveOutStatus(rowOrStatus) {
  if (!rowOrStatus || typeof rowOrStatus === 'string') {
    return rowOrStatus || 'NOT_OUT'
  }
  if (['PART_OUT', 'ALL_OUT'].includes(rowOrStatus.outStatus)) {
    return rowOrStatus.outStatus
  }
  if (rowOrStatus.applyOutStatus === 'APPLIED') {
    return 'OUT_APPLIED'
  }
  if (rowOrStatus.transferApplyStatus === 'APPLIED') {
    return 'TRANSFER_APPLIED'
  }
  if (rowOrStatus.transferApplyStatus === 'DONE') {
    return 'TRANSFER_DONE'
  }
  return rowOrStatus.outStatus || 'NOT_OUT'
}

function outStatusText(rowOrStatus) {
  const status = effectiveOutStatus(rowOrStatus)
  return {
    NOT_OUT: '未出库',
    TRANSFER_APPLIED: '已申请库存调拨',
    TRANSFER_DONE: '库存调拨已完成',
    OUT_APPLIED: '已申请出库',
    PART_OUT: '部分出库',
    ALL_OUT: '全部出库'
  }[status] || status || '-'
}

function outStatusType(rowOrStatus) {
  const status = effectiveOutStatus(rowOrStatus)
  return {
    NOT_OUT: 'info',
    TRANSFER_APPLIED: 'warning',
    TRANSFER_DONE: 'success',
    OUT_APPLIED: 'primary',
    PART_OUT: 'warning',
    ALL_OUT: 'success'
  }[status] || 'info'
}

function salesIssue(row) {
  if (row.status === 'PENDING') return '等待管理员审核'
  if (row.status === 'REJECTED') return '已驳回，可编辑后重新提交'
  if (effectiveOutStatus(row) === 'TRANSFER_APPLIED') return '已申请库存调拨，等待管理员确认或仓库执行'
  if (effectiveOutStatus(row) === 'TRANSFER_DONE') return '库存调拨已完成，可继续发起出库申请'
  if (row.status === 'APPROVED' && isOutboundApplyAvailable(row)) return '已审核，可发起出库申请'
  if (effectiveOutStatus(row) === 'OUT_APPLIED') return '已申请出库，等待仓库确认'
  if (row.outStatus === 'PART_OUT') return '存在未完成出库数量'
  if (row.outStatus === 'ALL_OUT') return '销售出库已完成'
  return '状态正常'
}

function salesIssuePriority(row) {
  if (row.status === 'PENDING') return 1
  if (effectiveOutStatus(row) === 'TRANSFER_APPLIED') return 2
  if (row.status === 'APPROVED' && isOutboundApplyAvailable(row)) return 3
  if (effectiveOutStatus(row) === 'TRANSFER_DONE') return 4
  if (effectiveOutStatus(row) === 'OUT_APPLIED') return 5
  if (row.status === 'REJECTED') return 4
  return 9
}

function renderCharts() {
  nextTick(() => {
    renderCustomerChart()
    renderStatusChart()
  })
}

function renderCustomerChart() {
  if (!customerChartRef.value) return
  if (!customerChartInstance) customerChartInstance = echarts.init(customerChartRef.value)
  const customerMap = new Map()
  salesRows.value.forEach((row) => {
    const name = row.customerName || customerName(row.customerId)
    const item = customerMap.get(name) || { name, amount: 0, count: 0 }
    item.amount += numberValue(row.totalAmount)
    item.count += 1
    customerMap.set(name, item)
  })
  const rows = [...customerMap.values()].sort((a, b) => b.amount - a.amount).slice(0, 8)
  customerChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const value = item.seriesName === '销售金额' ? formatCurrency(item.value) : `${item.value}单`
          return `${item.marker}${item.seriesName}: ${value}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { top: 0 },
    grid: { left: 56, right: 64, top: 48, bottom: 46, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.name),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        name: '销售金额',
        axisLabel: { formatter: (value) => `¥${value}` },
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '销售单数',
        axisLabel: { formatter: '{value}单' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '销售金额',
        type: 'bar',
        data: rows.map((item) => item.amount),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '销售单数',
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
  const statuses = ['PENDING', 'APPROVED', 'REJECTED', 'FINISHED']
  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#f59e0b', '#22c55e', '#ef4444', '#1677ff'],
    series: [
      {
        name: '销售状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: statuses.map((status) => ({
          name: statusText(status),
          value: salesRows.value.filter((row) => row.status === status).length
        }))
      }
    ]
  }, true)
}

function resizeCharts() {
  customerChartInstance?.resize()
  statusChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return `¥${numberValue(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(async () => {
  await loadOptions()
  await loadOrders()
  loadSalesAi()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  customerChartInstance?.dispose()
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
  font-size: 24px;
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

.outbound-transfer-alert {
  margin-top: 10px;
}

.row-hint {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.2;
}

.row-hint.danger {
  color: #d97706;
}

.form-line-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12px;
}

.total-amount {
  color: #102033;
  font-weight: 700;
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

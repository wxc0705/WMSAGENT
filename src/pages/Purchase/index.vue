<template>
  <div class="purchase-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="采购单列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">采购单总数</div>
              <div class="stat-value">{{ purchaseStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">待审核</div>
              <div class="stat-value">{{ purchaseStats.pending }}</div>
              <div class="stat-desc">管理员待审核</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">已申请入库</div>
              <div class="stat-value">{{ purchaseStats.inApplied }}</div>
              <div class="stat-desc">等待仓库确认</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">采购金额</div>
              <div class="stat-value">{{ formatCurrency(purchaseStats.amount) }}</div>
              <div class="stat-desc">采购单真实金额</div>
            </div>
          </div>

          <AiInsightCard
            title="AI 补货建议"
            description="根据安全库存、当前可用库存和近期销量生成采购参考"
            :data="purchaseAi"
            :loading="purchaseAiLoading"
            :error="purchaseAiError"
            :cache-label="purchaseAiCacheLabel"
            table-title="建议补货商品"
            advice-title="采购建议"
            primary-source="suggestions"
            extra-title="近期热销商品"
            extra-source="hotProducts"
            @refresh="refreshPurchaseAi"
            @action="handlePurchaseAiAction"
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
                placeholder="搜索采购单号/供应商/仓库/备注"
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
              <el-button @click="loadOrders">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="openCreate" v-if="hasPermission('purchase:add')">
                <el-icon><Plus /></el-icon>
                新增采购单              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.inStatus" placeholder="入库状态" clearable>
              <el-option v-for="item in inStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-select v-model="query.supplierId" placeholder="供应商" filterable clearable>
              <el-option v-for="item in suppliers" :key="item.id" :label="item.supplierName" :value="item.id" />
            </el-select>
            <el-select v-model="query.warehouseId" placeholder="目标仓库" filterable clearable>
              <el-option v-for="item in warehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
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
            <el-table-column prop="orderNo" label="采购单号" min-width="150" />
            <el-table-column label="供应商" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.supplierName || supplierName(row.supplierId) }}</template>
            </el-table-column>
            <el-table-column label="目标仓库" min-width="130" show-overflow-tooltip>
              <template #default="{ row }">{{ row.warehouseName || warehouseName(row.warehouseId) }}</template>
            </el-table-column>
            <el-table-column prop="totalQuantity" label="采购数量" width="90" align="right" />
            <el-table-column prop="receivedQuantity" label="已入库" width="90" align="right" />
            <el-table-column prop="totalAmount" label="金额" width="120" align="right">
              <template #default="{ row }">{{ formatCurrency(row.totalAmount) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="审批状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="inStatus" label="入库状态" width="110" align="center">
              <template #default="{ row }">
                <el-tag :type="inStatusType(row)" size="small" effect="plain">{{ inStatusText(row) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="预计到货" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.expectedArrivalDate) }}</template>
            </el-table-column>
            <el-table-column label="创建时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="操作" width="220" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)" v-if="hasPermission('purchase:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="openEdit(row)" v-if="canEdit(row)">
                  编辑
                </el-button>
                <el-button link type="success" size="small" @click="openAudit(row)" v-if="canAudit(row)">
                  审核
                </el-button>
                <el-button link type="primary" size="small" @click="openInbound(row)" v-if="canApplyInbound(row)">
                  入库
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

        <el-tab-pane label="采购执行分析" name="analysis" v-if="hasPermission('purchase:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>可申请入库</span>
              <strong>{{ purchaseStats.readyInbound }}</strong>
            </div>
            <div class="summary-item">
              <span>部分入库</span>
              <strong>{{ purchaseStats.partIn }}</strong>
            </div>
            <div class="summary-item">
              <span>全部入库</span>
              <strong>{{ purchaseStats.allIn }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">供应商采购金额排行</div>
              <div ref="supplierChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">采购状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('purchase:view')"
      type="purchase"
      filename="采购单列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新增采购单' : '编辑采购单'" width="980px" destroy-on-close>
      <el-form :model="form" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="采购单号">
              <el-input v-model="form.orderNo" placeholder="留空自动生成" :disabled="formMode === 'edit'" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="供应商" required>
              <el-select v-model="form.supplierId" filterable placeholder="选择供应商" style="width: 100%">
                <el-option v-for="item in activeSuppliers" :key="item.id" :label="item.supplierName" :value="item.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="目标仓库" required>
              <el-select v-model="form.warehouseId" filterable placeholder="选择仓库" style="width: 100%">
                <el-option v-for="item in activeWarehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="预计到货">
              <el-date-picker
                v-model="form.expectedArrivalDate"
                type="datetime"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="16">
            <el-form-item label="备注">
              <el-input v-model="form.remark" placeholder="采购用途说明或到货要求" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <div class="section-title">采购明细</div>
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
        <span class="total-amount">采购合计：{{ formatCurrency(formTotal) }}</span>
      </div>

      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm" :loading="submitLoading">
          {{ formMode === 'add' ? '保存' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="采购单详情" width="920px">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="采购单号">{{ detail.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="供应">{{ detail.supplierName || supplierName(detail.supplierId) }}</el-descriptions-item>
        <el-descriptions-item label="目标仓库">{{ detail.warehouseName || warehouseName(detail.warehouseId) }}</el-descriptions-item>
        <el-descriptions-item label="审批状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="入库状态">{{ inStatusText(detail) }}</el-descriptions-item>
        <el-descriptions-item label="总金">{{ formatCurrency(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="预计到货">{{ formatDateTime(detail.expectedArrivalDate) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ formatDateTime(detail.auditTime) }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="3">{{ detail.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div class="section-title">采购明细</div>
      <el-table :data="detailItems" border stripe>
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="spec" label="规格" min-width="120" />
        <el-table-column prop="quantity" label="采购数量" width="90" align="right" />
        <el-table-column prop="receivedQty" label="已入库" width="90" align="right" />
        <el-table-column prop="unitPrice" label="单价" width="100" align="right">
          <template #default="{ row }">{{ formatCurrency(row.unitPrice) }}</template>
        </el-table-column>
        <el-table-column prop="subtotal" label="小计" width="120" align="right">
          <template #default="{ row }">{{ formatCurrency(row.subtotal) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="auditVisible" title="采购审核" width="520px">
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

    <el-dialog v-model="inboundVisible" title="申请采购入库" width="920px">
      <el-alert
        type="info"
        :closable="false"
        title="保存后会生成入库单，采购单标记为已申请入库，仓库专员在“入库单处理”中确认后才会写入库存。"
      />
      <div class="section-title">入库明细</div>
      <el-table :data="inboundItems" border>
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="quantity" label="采购数量" width="90" align="right" />
        <el-table-column prop="receivedQty" label="已入库" width="90" align="right" />
        <el-table-column label="本次入库" width="140">
          <template #default="{ row }">
            <el-input-number v-model="row.inQty" :min="0" :max="remainingQty(row)" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="入库库位" width="220">
          <template #default="{ row }">
            <el-select v-model="row.locationId" placeholder="选择库位" filterable style="width: 100%">
              <el-option
                v-for="item in row.locationOptions || []"
                :key="item.id"
                :label="`${item.locationCode} / ${item.occupancyStatus || '可用'}`"
                :value="item.id"
              />
            </el-select>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="inboundVisible = false">取消</el-button>
        <el-button type="primary" @click="submitInbound">生成入库单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import echarts from '../../utils/echarts.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Plus, RefreshRight, Search } from '@element-plus/icons-vue'
import { addPurchaseOrder, auditPurchaseOrder, deletePurchaseOrder, getPurchaseOrderById, getPurchaseOrderList, updatePurchaseOrder } from '../../api/purchase.js'
import { createStockIn } from '../../api/stockIn.js'
import { getSupplierList } from '../../api/supplier.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { getProductList } from '../../api/product.js'
import { getLocationList } from '../../api/location.js'
import { getPurchaseAiReplenishment } from '../../api/agent.js'
import AiInsightCard from '../../components/AiInsightCard.vue'
import ExportButton from '../../components/ExportButton.vue'
import { formatDateTime } from '../../utils/date.js'
import { hasPermission } from '../../utils/permission.js'
import { useAiAnalysis } from '../../hooks/useAiAnalysis.js'
import { readField } from '../../utils/fieldAlias.js'
import { unwrapList, unwrapResult as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const advancedVisible = ref(false)
const loading = ref(false)
const purchaseRows = ref([])
const suppliers = ref([])
const warehouses = ref([])
const products = ref([])
const locations = ref([])
const searchTimer = ref(null)
const supplierChartRef = ref(null)
const statusChartRef = ref(null)
let supplierChartInstance = null
let statusChartInstance = null

const purchaseAiCacheKey = 'wms:ai:purchase:replenishment:v2'
const {
  data: purchaseAi,
  loading: purchaseAiLoading,
  error: purchaseAiError,
  cacheLabel: purchaseAiCacheLabel,
  load: loadPurchaseAi,
  refresh: refreshPurchaseAi
} = useAiAnalysis(purchaseAiCacheKey, getPurchaseAiReplenishment, 'AI 补货建议失败')

const query = reactive({
  statusTab: 'all',
  search: '',
  inStatus: '',
  supplierId: null,
  warehouseId: null,
  dateRange: []
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const formVisible = ref(false)
const detailVisible = ref(false)
const auditVisible = ref(false)
const inboundVisible = ref(false)
const submitLoading = ref(false)
const formMode = ref('add')
const formItems = ref([])
const detailItems = ref([])
const inboundItems = ref([])
const selectedOrder = ref(null)

const form = reactive({
  id: null,
  orderNo: '',
  supplierId: null,
  warehouseId: null,
  expectedArrivalDate: '',
  remark: ''
})
const detail = reactive({})
const auditForm = reactive({ id: null, status: 'APPROVED', auditRemark: '' })

const inStatusOptions = [
  { label: '未入库', value: 'NOT_IN' },
  { label: '已申请入库', value: 'IN_APPLIED' },
  { label: '部分入库', value: 'PART_IN' },
  { label: '全部入库', value: 'ALL_IN' }
]

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const supplierMap = computed(() => Object.fromEntries(suppliers.value.map((item) => [item.id, item.supplierName])))
const warehouseMap = computed(() => Object.fromEntries(warehouses.value.map((item) => [item.id, item.warehouseName])))
const activeSuppliers = computed(() => suppliers.value.filter((item) => Number(item.status ?? 1) === 1))
const activeWarehouses = computed(() => warehouses.value.filter((item) => Number(item.status ?? 1) === 1))
const activeProducts = computed(() => products.value.filter((item) => Number(item.status ?? 1) === 1))

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return purchaseRows.value.slice(start, start + pagination.pageSize)
})

const formTotal = computed(() => {
  return formItems.value.reduce((sum, item) => sum + numberValue(item.quantity) * numberValue(item.unitPrice), 0)
})

const purchaseStats = computed(() => {
  const rows = purchaseRows.value
  return {
    total: rows.length,
    pending: rows.filter((row) => row.status === 'PENDING').length,
    inApplied: rows.filter((row) => effectiveInStatus(row) === 'IN_APPLIED').length,
    readyInbound: rows.filter((row) => canApplyInbound(row)).length,
    partIn: rows.filter((row) => row.inStatus === 'PART_IN').length,
    allIn: rows.filter((row) => row.inStatus === 'ALL_IN').length,
    amount: rows.reduce((sum, row) => sum + numberValue(row.totalAmount), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.inStatus,
    query.supplierId ? 'supplier' : '',
    query.warehouseId ? 'warehouse' : '',
    query.dateRange?.length ? 'date' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: query.statusTab === 'all' ? '' : query.statusTab,
    inStatus: query.inStatus,
    supplierId: query.supplierId,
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
    const result = await getPurchaseOrderList(buildQueryParams())
    purchaseRows.value = unwrapList(result)
    pagination.total = purchaseRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载采购单失败', error)
    purchaseRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [supplierRes, warehouseRes, productRes] = await Promise.all([
    getSupplierList({}),
    getWarehouseList({}),
    getProductList({})
  ])
  suppliers.value = unwrapList(supplierRes)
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
    inStatus: '',
    supplierId: null,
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

function supplierName(id) {
  return supplierMap.value[id] || id || '-'
}

function warehouseName(id) {
  return warehouseMap.value[id] || id || '-'
}

function resetForm() {
  Object.assign(form, {
    id: null,
    orderNo: '',
    supplierId: null,
    warehouseId: null,
    expectedArrivalDate: '',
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

function handlePurchaseAiAction(row) {
  openCreate()
  const productId = readField(row, ['productId', 'product_id'])
  if (!productId) {
    ElMessage.info('已打开新增采购单，请补充采购明细')
    return
  }

  const firstItem = formItems.value[0]
  firstItem.productId = Number(productId)
  firstItem.quantity = suggestedPurchaseQty(row)
  fillProduct(firstItem)
  ElMessage.success('已带入 AI 建议商品，请补充供应商和目标仓库')
}

function suggestedPurchaseQty(row) {
  const safeStock = numberValue(readField(row, ['safeStock', 'safe_stock']))
  const availableNum = numberValue(readField(row, ['availableNum', 'available_num']))
  const sales30d = numberValue(readField(row, ['sales30d', 'sales_30d']))
  const dailyAverage = Math.ceil(sales30d / 30)
  let targetStock = Math.max(safeStock * 2, dailyAverage * 14)
  if (!targetStock) targetStock = Math.max(safeStock, 1)
  return Math.max(targetStock - availableNum, 1)
}

async function openEdit(row) {
  const result = unwrap(await getPurchaseOrderById(row.id))
  const order = result?.order || row
  const items = result?.items || []
  formMode.value = 'edit'
  Object.assign(form, {
    id: order.id,
    orderNo: order.orderNo,
    supplierId: order.supplierId,
    warehouseId: order.warehouseId,
    expectedArrivalDate: formDate(order.expectedArrivalDate),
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
  if (product) row.unitPrice = numberValue(product.purchasePrice || row.unitPrice)
}

async function submitForm() {
  if (!form.supplierId || !form.warehouseId || formItems.value.some((item) => !item.productId || !item.quantity)) {
    ElMessage.warning('请完整填写采购单和明')
    return
  }
  submitLoading.value = true
  try {
    const payload = {
      order: {
        id: form.id,
        orderNo: form.orderNo,
        supplierId: form.supplierId,
        warehouseId: form.warehouseId,
        expectedArrivalDate: form.expectedArrivalDate,
        remark: form.remark,
        status: 'PENDING',
        inStatus: 'NOT_IN'
      },
      items: formItems.value.map((item, index) => ({
        productId: item.productId,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        sortNo: index + 1
      }))
    }
    if (formMode.value === 'add') {
      await addPurchaseOrder(payload)
      ElMessage.success('采购单已创建')
    } else {
      await updatePurchaseOrder(payload)
      ElMessage.success('采购单已更新并回到待审核')
    }
    formVisible.value = false
    loadOrders()
  } finally {
    submitLoading.value = false
  }
}

async function openDetail(row) {
  const result = unwrap(await getPurchaseOrderById(row.id))
  Object.assign(detail, result?.order || row)
  detailItems.value = result?.items || []
  detailVisible.value = true
}

function openAudit(row) {
  Object.assign(auditForm, { id: row.id, status: 'APPROVED', auditRemark: '同意采购' })
  auditVisible.value = true
}

async function submitAudit() {
  await auditPurchaseOrder(auditForm.id, { status: auditForm.status, auditRemark: auditForm.auditRemark })
  ElMessage.success('审核完成')
  auditVisible.value = false
  loadOrders()
}

async function openInbound(row) {
  if (!isInboundApplyAvailable(row)) {
    ElMessage.warning('该采购单已申请入库，不能重复申请')
    return
  }
  const result = unwrap(await getPurchaseOrderById(row.id))
  selectedOrder.value = result?.order || row
  inboundItems.value = (result?.items || []).map((item) => ({
    ...item,
    inQty: remainingQty(item),
    locationId: null,
    locationOptions: []
  })).filter((item) => item.inQty > 0)
  const locationRes = await getLocationList(selectedOrder.value.warehouseId)
  const locationData = unwrap(locationRes)
  locations.value = Array.isArray(locationData) ? locationData : []
  inboundItems.value.forEach((item) => {
    item.locationOptions = buildInboundLocationOptions(item.productId)
  })
  inboundVisible.value = true
}

async function submitInbound() {
  const items = inboundItems.value
    .filter((item) => numberValue(item.inQty) > 0)
    .map((item) => ({
      sourceItemId: item.id,
      productId: item.productId,
      quantity: item.inQty,
      locationId: item.locationId
    }))
  if (!items.length || items.some((item) => !item.locationId)) {
    ElMessage.warning('请填写本次入库数量并选择库位')
    return
  }
  await createStockIn({
    sourceType: 'PURCHASE',
    sourceId: selectedOrder.value.id,
    warehouseId: selectedOrder.value.warehouseId,
    supplierId: selectedOrder.value.supplierId,
    remark: `采购单 ${selectedOrder.value.orderNo || selectedOrder.value.id} 到货入库`,
    items
  })
  ElMessage.success('入库单已生成，采购单已标记为已申请入')
  inboundVisible.value = false
  loadOrders()
}

function handleMoreCommand(command, row) {
  if (command === 'delete') removeOrder(row)
}

async function removeOrder(row) {
  await ElMessageBox.confirm(`确认删除采购单 ${row.orderNo || row.id}？`, '删除确认', { type: 'warning' })
  await deletePurchaseOrder(row.id)
  ElMessage.success('已删')
  loadOrders()
}

function canEdit(row) {
  return ['PENDING', 'REJECTED'].includes(row.status)
    && isInboundApplyAvailable(row)
    && hasPermission('purchase:edit')
}

function canAudit(row) {
  return row.status === 'PENDING' && hasPermission('purchase:approve')
}

function canApplyInbound(row) {
  return row.status === 'APPROVED'
    && isInboundApplyAvailable(row)
    && hasPermission('stockInApproval:add')
}

function canDelete(row) {
  return ['PENDING', 'REJECTED', 'CANCELLED'].includes(row.status)
    && hasPermission('purchase:delete')
}

function isInboundApplyAvailable(row) {
  return (!row.inStatus || row.inStatus === 'NOT_IN')
    && row.applyInStatus !== 'APPLIED'
}

function remainingQty(row) {
  return Math.max(0, numberValue(row.quantity) - numberValue(row.receivedQty))
}

function buildInboundLocationOptions(productId) {
  return (locations.value || []).filter((item) => {
    const sameProduct = productId && String(item.productId || '') === String(productId)
    const emptyLocation = numberValue(item.stockNum) === 0 && numberValue(item.lockedNum) === 0
    return sameProduct || emptyLocation
  })
}

function inboundLocationLabel(item) {
  if (item?.productId) {
    return `${item.locationCode} / 同商品/ 当前 ${numberValue(item.stockNum)}`
  }
  return `${item.locationCode} / 空库位`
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

function effectiveInStatus(rowOrStatus) {
  if (!rowOrStatus || typeof rowOrStatus === 'string') {
    return rowOrStatus || 'NOT_IN'
  }
  if (['PART_IN', 'ALL_IN'].includes(rowOrStatus.inStatus)) {
    return rowOrStatus.inStatus
  }
  if (rowOrStatus.applyInStatus === 'APPLIED') {
    return 'IN_APPLIED'
  }
  return rowOrStatus.inStatus || 'NOT_IN'
}

function inStatusText(rowOrStatus) {
  const status = effectiveInStatus(rowOrStatus)
  return {
    NOT_IN: '未入库',
    IN_APPLIED: '已申请入库',
    PART_IN: '部分入库',
    ALL_IN: '全部入库'
  }[status] || status || '-'
}

function inStatusType(rowOrStatus) {
  const status = effectiveInStatus(rowOrStatus)
  return {
    NOT_IN: 'info',
    IN_APPLIED: 'primary',
    PART_IN: 'warning',
    ALL_IN: 'success'
  }[status] || 'info'
}

function purchaseIssue(row) {
  if (row.status === 'PENDING') return '等待管理员审核'
  if (row.status === 'REJECTED') return '已驳回，可编辑后重新提交'
  if (row.status === 'APPROVED' && isInboundApplyAvailable(row)) return '已审核，可发起入库申请'
  if (effectiveInStatus(row) === 'IN_APPLIED') return '已申请入库，等待仓库确认'
  if (row.inStatus === 'PART_IN') return '存在未完成入库数量'
  if (row.inStatus === 'ALL_IN') return '采购入库已完成'
  return '状态正常'
}

function purchaseIssuePriority(row) {
  if (row.status === 'PENDING') return 1
  if (row.status === 'APPROVED' && isInboundApplyAvailable(row)) return 2
  if (effectiveInStatus(row) === 'IN_APPLIED') return 3
  if (row.status === 'REJECTED') return 4
  return 9
}

function renderCharts() {
  nextTick(() => {
    renderSupplierChart()
    renderStatusChart()
  })
}

function renderSupplierChart() {
  if (!supplierChartRef.value) return
  if (!supplierChartInstance) supplierChartInstance = echarts.init(supplierChartRef.value)
  const supplierMap = new Map()
  purchaseRows.value.forEach((row) => {
    const name = row.supplierName || supplierName(row.supplierId)
    const item = supplierMap.get(name) || { name, amount: 0, count: 0 }
    item.amount += numberValue(row.totalAmount)
    item.count += 1
    supplierMap.set(name, item)
  })
  const rows = [...supplierMap.values()].sort((a, b) => b.amount - a.amount).slice(0, 8)
  supplierChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const value = item.seriesName === '采购金额' ? formatCurrency(item.value) : `${item.value}单`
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
        name: '采购金额',
        axisLabel: { formatter: (value) => `¥${value}` },
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '采购单数',
        axisLabel: { formatter: '{value}单' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '采购金额',
        type: 'bar',
        data: rows.map((item) => item.amount),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '采购单数',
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
        name: '采购状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: statuses.map((status) => ({
          name: statusText(status),
          value: purchaseRows.value.filter((row) => row.status === status).length
        }))
      }
    ]
  }, true)
}

function resizeCharts() {
  supplierChartInstance?.resize()
  statusChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return `¥${numberValue(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function formDate(value) {
  const text = formatDateTime(value)
  return text === '-' ? '' : text
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(async () => {
  await loadOptions()
  await loadOrders()
  loadPurchaseAi()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  supplierChartInstance?.dispose()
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

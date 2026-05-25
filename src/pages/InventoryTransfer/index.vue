<template>
  <div class="transfer-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="调拨单列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">调拨单总数</div>
              <div class="stat-value">{{ transferStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">待执行单数</div>
              <div class="stat-value">{{ transferStats.pending }}</div>
              <div class="stat-desc">仓库专员待执行</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">已完成单数</div>
              <div class="stat-value">{{ transferStats.done }}</div>
              <div class="stat-desc">已写入出入库流水</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">调拨数量</div>
              <div class="stat-value">{{ transferStats.quantity }}</div>
              <div class="stat-desc">调拨单明细合计</div>
            </div>
          </div>

          <div class="table-toolbar">
            <div class="left-tools">
              <el-radio-group v-model="query.statusTab" @change="handleImmediateSearch" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="PENDING">待执行</el-radio-button>
                <el-radio-button value="PROCESSING">处理中</el-radio-button>
                <el-radio-button value="DONE">已完成</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索调拨单号/商品/仓库/备注"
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
              <el-button @click="loadTransfers">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="openCreate" v-if="hasPermission('inventoryTransfer:add')">
                <el-icon><Plus /></el-icon>
                新增调拨单
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.warehouseId" placeholder="相关仓库" filterable clearable>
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
            <el-table-column prop="transferNo" label="调拨单号" min-width="150" />
            <el-table-column label="调拨日期" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.transferDate) }}</template>
            </el-table-column>
            <el-table-column prop="fromWarehouseNames" label="调出仓库" min-width="150" show-overflow-tooltip />
            <el-table-column prop="toWarehouseNames" label="调入仓库" min-width="150" show-overflow-tooltip />
            <el-table-column prop="totalNum" label="调拨数量" width="90" align="right" />
            <el-table-column prop="status" label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createUserName" label="创建人" width="110" />
            <el-table-column label="创建时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="执行时间" width="150" align="center">
              <template #default="{ row }">{{ formatDateTime(row.approveTime) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="操作" width="220" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openDetail(row)" v-if="hasPermission('inventoryTransfer:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="openEdit(row)" v-if="canEdit(row)">
                  编辑
                </el-button>
                <el-button link type="success" size="small" @click="finish(row)" v-if="canExecute(row)">
                  执行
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

        <el-tab-pane label="调拨执行分析" name="analysis" v-if="hasPermission('inventoryTransfer:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>可执行调拨单</span>
              <strong>{{ transferStats.executable }}</strong>
            </div>
            <div class="summary-item">
              <span>待执行调拨数量</span>
              <strong>{{ transferStats.pendingQty }}</strong>
            </div>
            <div class="summary-item">
              <span>已完成调拨数量</span>
              <strong>{{ transferStats.doneQty }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">调出仓库调拨数量排行</div>
              <div ref="warehouseChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">调拨状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('inventoryTransfer:view')"
      type="inventoryTransfer"
      filename="库存调拨列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="formVisible" :title="formMode === 'add' ? '新增调拨单' : '编辑调拨单'" width="1080px" destroy-on-close>
      <el-form :model="form" label-width="96px">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="调拨单号">
              <el-input v-model="form.transferNo" placeholder="留空自动生成" :disabled="formMode === 'edit'" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="调拨日期">
              <el-date-picker
                v-model="form.transferDate"
                type="datetime"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="备注">
              <el-input v-model="form.remark" placeholder="调拨原因或交接说明" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <div class="section-title">调拨明细</div>
      <el-table :data="formItems" border>
        <el-table-column label="商品" min-width="220">
          <template #default="{ row }">
            <el-select v-model="row.productId" filterable placeholder="商品" style="width: 100%" @change="handleProductChange(row)">
              <el-option
                v-for="item in activeProducts"
                :key="item.id"
                :label="`${item.skuCode} / ${item.productName}`"
                :value="item.id"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="120">
          <template #default="{ row }">
            <el-input-number v-model="row.quantity" :min="1" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="调出仓库" width="170">
          <template #default="{ row }">
            <el-select v-model="row.fromWarehouseId" placeholder="仓库" style="width: 100%" @change="loadRowLocations(row, 'from')">
              <el-option v-for="item in row.fromWarehouseOptions" :key="item.id" :label="item.warehouseName" :value="item.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="调出库位" width="190">
          <template #default="{ row }">
            <el-select v-model="row.fromLocationId" placeholder="库位" filterable style="width: 100%" @change="handleFromLocationChange(row)">
              <el-option v-for="item in row.fromLocations" :key="item.id" :label="fromLocationLabel(item)" :value="item.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="调入仓库" width="170">
          <template #default="{ row }">
            <el-select v-model="row.toWarehouseId" placeholder="仓库" style="width: 100%" @change="loadRowLocations(row, 'to')">
              <el-option v-for="item in activeWarehouses" :key="item.id" :label="item.warehouseName" :value="item.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="调入库位" min-width="220">
          <template #default="{ row }">
            <el-select v-model="row.toLocationId" placeholder="空库位或同商品库位" filterable style="width: 100%">
              <el-option v-for="item in row.toLocations" :key="item.id" :label="toLocationLabel(item)" :value="item.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" @click="removeFormItem($index)" :disabled="formItems.length === 1">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="form-line-footer">
        <el-button :icon="Plus" @click="addItem">添加明细</el-button>
        <span class="total-amount">调拨数量：{{ formTotalQty }}</span>
      </div>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="submitForm" :loading="submitLoading">
          {{ formMode === 'add' ? '保存' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="调拨单详情" width="1040px">
      <el-descriptions class="transfer-detail-descriptions" :column="3" border>
        <el-descriptions-item label="调拨单号">{{ detail.transferNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="调拨日期">{{ formatDateTime(detail.transferDate) }}</el-descriptions-item>
        <el-descriptions-item label="调出仓库">{{ detail.fromWarehouseNames || '-' }}</el-descriptions-item>
        <el-descriptions-item label="调入仓库">{{ detail.toWarehouseNames || '-' }}</el-descriptions-item>
        <el-descriptions-item label="调拨数量">{{ detail.totalNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="执行时间">{{ formatDateTime(detail.approveTime) }}</el-descriptions-item>
        <el-descriptions-item label="备注">{{ detail.remark || '-' }}</el-descriptions-item>
      </el-descriptions>

      <el-alert
        v-if="hasMissingTransferLocation"
        class="transfer-detail-alert"
        type="warning"
        :closable="false"
        show-icon
        title="该调拨申请已匹配其他仓库可调库存，但调入库位尚未指定。请先编辑调拨单选择调入库位，或维护目标仓库库位后再执行。"
      />

      <div class="section-title">调拨明细</div>
      <el-table :data="detailItems" border stripe>
        <el-table-column prop="skuCode" label="SKU" width="120" />
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="quantity" label="数量" width="90" align="right" />
        <el-table-column label="调出仓库" min-width="130">
          <template #default="{ row }">{{ warehouseName(row.fromWarehouseId) }}</template>
        </el-table-column>
        <el-table-column label="调出库位" min-width="120">
          <template #default="{ row }">{{ transferOutLocationText(row) }}</template>
        </el-table-column>
        <el-table-column label="调入仓库" min-width="130">
          <template #default="{ row }">{{ warehouseName(row.toWarehouseId) }}</template>
        </el-table-column>
        <el-table-column label="调入库位" min-width="120">
          <template #default="{ row }">{{ transferInLocationText(row) }}</template>
        </el-table-column>
      </el-table>

      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button type="primary" @click="openEdit(detail)" v-if="hasMissingTransferLocation && canEdit(detail)">补充库位</el-button>
        <el-button type="success" @click="finish(detail)" v-if="canExecute(detail)" :disabled="hasMissingTransferLocation">执行调拨</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import echarts from '../../utils/echarts.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Plus, RefreshRight, Search } from '@element-plus/icons-vue'
import ExportButton from '../../components/ExportButton.vue'
import { createInventoryTransfer, deleteInventoryTransfer, finishInventoryTransfer, getInventoryTransferById, getInventoryTransferList, updateInventoryTransfer } from '../../api/inventoryTransfer.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { getProductList } from '../../api/product.js'
import { getLocationList } from '../../api/location.js'
import { getInventoryList } from '../../api/inventory.js'
import { formatDateTime } from '../../utils/date.js'
import { hasPermission } from '../../utils/permission.js'
import { unwrapList as normalizeList, unwrapResult as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const advancedVisible = ref(false)
const loading = ref(false)
const submitLoading = ref(false)
const transferRows = ref([])
const warehouses = ref([])
const products = ref([])
const allLocations = ref([])
const searchTimer = ref(null)
const formVisible = ref(false)
const detailVisible = ref(false)
const formMode = ref('add')
const formItems = ref([])
const detailItems = ref([])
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

const form = reactive({
  id: null,
  transferNo: '',
  transferDate: '',
  remark: '',
  status: 'PENDING'
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const warehouseMap = computed(() => Object.fromEntries(warehouses.value.map((item) => [item.id, item.warehouseName])))
const locationMap = computed(() => Object.fromEntries(allLocations.value.map((item) => [item.id, item.locationCode])))
const activeWarehouses = computed(() => warehouses.value.filter((item) => Number(item.status ?? 1) === 1))
const activeProducts = computed(() => products.value.filter((item) => Number(item.status ?? 1) === 1))

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return transferRows.value.slice(start, start + pagination.pageSize)
})

const formTotalQty = computed(() => {
  return formItems.value.reduce((sum, item) => sum + numberValue(item.quantity), 0)
})

const hasMissingTransferLocation = computed(() => {
  return detailItems.value.some((item) => !item.toLocationId)
})

const transferStats = computed(() => {
  const rows = transferRows.value
  const pendingRows = rows.filter((row) => ['PENDING', 'APPROVED'].includes(row.status))
  const doneRows = rows.filter((row) => row.status === 'DONE')
  return {
    total: rows.length,
    pending: pendingRows.length,
    done: doneRows.length,
    executable: pendingRows.length,
    pendingQty: pendingRows.reduce((sum, row) => sum + numberValue(row.totalNum), 0),
    doneQty: doneRows.reduce((sum, row) => sum + numberValue(row.totalNum), 0),
    quantity: rows.reduce((sum, row) => sum + numberValue(row.totalNum), 0)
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

async function loadTransfers() {
  loading.value = true
  try {
    const result = await getInventoryTransferList(buildQueryParams())
    transferRows.value = normalizeList(result)
    pagination.total = transferRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载调拨单失败', error)
    transferRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [warehouseRes, productRes, locationRes] = await Promise.all([
    getWarehouseList({}),
    getProductList({}),
    getLocationList({})
  ])
  warehouses.value = normalizeList(warehouseRes)
  products.value = normalizeList(productRes)
  allLocations.value = normalizeList(locationRes)
}

function handleSearch() {
  clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(handleImmediateSearch, 300)
}

function handleImmediateSearch() {
  pagination.currentPage = 1
  loadTransfers()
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

function warehouseName(id) {
  return warehouseMap.value[id] || id || '-'
}

function locationName(id) {
  return locationMap.value[id] || id || '-'
}

function transferOutLocationText(row) {
  return row.actualFromLocationCodes || row.fromLocationCode || locationName(row.fromLocationId)
}

function transferInLocationText(row) {
  return row.toLocationCode || locationName(row.toLocationId)
}

function resetForm() {
  Object.assign(form, {
    id: null,
    transferNo: '',
    transferDate: '',
    remark: '',
    status: 'PENDING'
  })
  formItems.value = []
}

function addItem() {
  formItems.value.push({
    productId: null,
    quantity: 1,
    fromWarehouseId: null,
    fromLocationId: null,
    toWarehouseId: null,
    toLocationId: null,
    fromLocations: [],
    toLocations: [],
    fromWarehouseOptions: [],
    productInventories: []
  })
}

function removeFormItem(index) {
  if (formItems.value.length === 1) return
  formItems.value.splice(index, 1)
}

function openCreate() {
  formMode.value = 'add'
  resetForm()
  addItem()
  formVisible.value = true
}

async function openEdit(row) {
  const result = unwrap(await getInventoryTransferById(row.id))
  const transfer = result?.transfer || row
  const items = result?.items || []
  formMode.value = 'edit'
  Object.assign(form, {
    id: transfer.id,
    transferNo: transfer.transferNo,
    transferDate: formDate(transfer.transferDate),
    remark: transfer.remark || '',
    status: 'PENDING'
  })
  formItems.value = []
  for (const item of items) {
    formItems.value.push(await hydrateTransferItem(item))
  }
  if (!formItems.value.length) addItem()
  formVisible.value = true
}

async function hydrateTransferItem(item) {
  const row = {
    productId: item.productId,
    quantity: numberValue(item.quantity) || 1,
    fromWarehouseId: null,
    fromLocationId: null,
    toWarehouseId: null,
    toLocationId: null,
    fromLocations: [],
    toLocations: [],
    fromWarehouseOptions: [],
    productInventories: []
  }
  await handleProductChange(row)
  row.fromWarehouseId = item.fromWarehouseId
  await loadRowLocations(row, 'from', item.fromLocationId)
  row.toWarehouseId = item.toWarehouseId
  await loadRowLocations(row, 'to', item.toLocationId)
  return row
}

function sameId(a, b) {
  return String(a ?? '') === String(b ?? '')
}

function uniqueById(list, key = 'id') {
  const map = new Map()
  list.forEach((item) => {
    if (!item || item[key] === undefined || item[key] === null) return
    if (!map.has(item[key])) {
      map.set(item[key], item)
    }
  })
  return Array.from(map.values())
}

function buildTransferOutWarehouses(inventories) {
  const map = new Map(activeWarehouses.value.map((item) => [String(item.id), item]))
  return uniqueById(
    inventories
      .filter((item) => numberValue(item.availableNum) > 0)
      .map((item) => map.get(String(item.warehouseId)))
      .filter(Boolean)
  )
}

function buildTransferOutLocations(row, warehouseId) {
  return uniqueById(
    (row.productInventories || [])
      .filter((item) => sameId(item.warehouseId, warehouseId))
      .filter((item) => numberValue(item.availableNum) > 0)
      .map((item) => ({
        id: item.locationId,
        locationId: item.locationId,
        locationCode: item.locationCode,
        skuCode: item.skuCode,
        productName: item.productName,
        availableNum: item.availableNum
      }))
      .filter((item) => item.id !== null && item.id !== undefined)
  )
}

function buildTransferInLocations(row, warehouseId, locations) {
  return uniqueById(
    locations.filter((item) => {
      const sameProduct = row.productId && sameId(item.productId, row.productId)
      const emptyLocation = numberValue(item.stockNum) === 0 && numberValue(item.lockedNum) === 0
      const sameSourceLocation = sameId(row.fromWarehouseId, warehouseId) && sameId(row.fromLocationId, item.id)
      return !sameSourceLocation && (sameProduct || emptyLocation)
    })
  )
}

async function handleProductChange(row) {
  row.fromWarehouseId = null
  row.fromLocationId = null
  row.toWarehouseId = null
  row.toLocationId = null
  row.fromLocations = []
  row.toLocations = []
  row.fromWarehouseOptions = []
  row.productInventories = []

  if (!row.productId) return

  const inventories = normalizeList(await getInventoryList({ productId: row.productId }))
    .filter((item) => numberValue(item.availableNum) > 0)
  row.productInventories = inventories
  row.fromWarehouseOptions = buildTransferOutWarehouses(inventories)

  if (row.fromWarehouseOptions.length === 1) {
    row.fromWarehouseId = row.fromWarehouseOptions[0].id
    await loadRowLocations(row, 'from')
  }
}

async function handleFromLocationChange(row) {
  if (row.toWarehouseId) {
    await loadRowLocations(row, 'to')
  }
}

async function loadRowLocations(row, side, preferredLocationId = null) {
  const warehouseId = side === 'from' ? row.fromWarehouseId : row.toWarehouseId
  if (!warehouseId) {
    if (side === 'from') {
      row.fromLocations = []
      row.fromLocationId = null
    } else {
      row.toLocations = []
      row.toLocationId = null
    }
    return
  }

  if (side === 'from') {
    row.fromLocations = buildTransferOutLocations(row, warehouseId)
    row.fromLocationId = preferredLocationId || null
    if (row.toWarehouseId) {
      await loadRowLocations(row, 'to')
    }
    return
  }

  const list = normalizeList(await getLocationList({ warehouseId, status: 1 }))
  row.toLocations = buildTransferInLocations(row, warehouseId, list)
  row.toLocationId = preferredLocationId || null
  if (!row.toLocations.length) {
    ElMessage.warning('调入仓库暂无可用库位，请选择空库位或同商品库位')
  }
}

function fromLocationLabel(item) {
  const available = numberValue(item.availableNum)
  const product = item.skuCode || item.productName ? ` / ${item.skuCode || item.productName}` : ''
  return `${item.locationCode}${product} / 可用 ${available}`
}

function toLocationLabel(item) {
  if (item.productId) {
    return `${item.locationCode} / 同商品 / 当前 ${numberValue(item.stockNum)}`
  }
  return `${item.locationCode} / 空库位`
}

async function submitForm() {
  const items = formItems.value.map(({ fromLocations, toLocations, fromWarehouseOptions, productInventories, ...item }) => item)
  if (items.some((item) => !item.productId || !item.quantity || !item.fromWarehouseId || !item.fromLocationId || !item.toWarehouseId || !item.toLocationId)) {
    ElMessage.warning('请完整填写调拨明细')
    return
  }
  submitLoading.value = true
  try {
    const payload = {
      transfer: { ...form, status: 'PENDING' },
      items
    }
    if (formMode.value === 'add') {
      await createInventoryTransfer(payload)
      ElMessage.success('调拨单已创建')
    } else {
      await updateInventoryTransfer(payload)
      ElMessage.success('调拨单已更新')
    }
    formVisible.value = false
    loadTransfers()
  } finally {
    submitLoading.value = false
  }
}

async function openDetail(row) {
  const result = unwrap(await getInventoryTransferById(row.id))
  Object.assign(detail, result?.transfer || row)
  detailItems.value = result?.items || []
  detailVisible.value = true
}

async function finish(row) {
  await ElMessageBox.confirm(`确认执行调拨单 ${row.transferNo || row.id}？`, '执行调拨', { type: 'warning' })
  await finishInventoryTransfer(row.id)
  ElMessage.success('调拨已执行')
  detailVisible.value = false
  loadTransfers()
}

function handleMoreCommand(command, row) {
  if (command === 'delete') remove(row)
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除调拨单 ${row.transferNo || row.id}？`, '删除确认', { type: 'warning' })
  await deleteInventoryTransfer(row.id)
  ElMessage.success('已删除')
  loadTransfers()
}

function canEdit(row) {
  return row.status === 'PENDING' && hasPermission('inventoryTransfer:edit')
}

function canExecute(row) {
  return ['PENDING', 'APPROVED'].includes(row.status) && hasPermission('inventoryTransfer:edit')
}

function canDelete(row) {
  return ['PENDING', 'CANCELLED'].includes(row.status) && hasPermission('inventoryTransfer:delete')
}

function statusText(status) {
  return {
    PENDING: '待执行',
    APPROVED: '已审核',
    PROCESSING: '处理中',
    DONE: '已完成',
    CANCELLED: '已取消'
  }[status] || status || '-'
}

function statusType(status) {
  return {
    PENDING: 'warning',
    APPROVED: 'primary',
    PROCESSING: 'info',
    DONE: 'success',
    CANCELLED: 'info'
  }[status] || 'info'
}

function transferIssue(row) {
  if (['PENDING', 'APPROVED'].includes(row.status)) return '待执行，确认调拨方案后生成调出/调入流水'
  if (row.status === 'PROCESSING') return '系统正在处理，请稍后刷新'
  if (row.status === 'DONE') return '调拨已完成'
  return '状态需复核'
}

function transferIssuePriority(row) {
  if (['PENDING', 'APPROVED'].includes(row.status)) return 1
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
  transferRows.value.forEach((row) => {
    const names = String(row.fromWarehouseNames || '-').split(',').filter(Boolean)
    names.forEach((name) => {
      const item = warehouseMap.get(name) || { name, qty: 0, count: 0 }
      item.qty += numberValue(row.totalNum)
      item.count += 1
      warehouseMap.set(name, item)
    })
  })
  const rows = [...warehouseMap.values()].sort((a, b) => b.qty - a.qty).slice(0, 8)
  warehouseChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const unit = item.seriesName === '调拨数量' ? '' : '单'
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
        name: '调拨数量',
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '调拨单数',
        axisLabel: { formatter: '{value}单' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '调拨数量',
        type: 'bar',
        data: rows.map((item) => item.qty),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '调拨单数',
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
  const statuses = ['PENDING', 'PROCESSING', 'DONE', 'CANCELLED']
  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#f59e0b', '#1677ff', '#22c55e', '#94a3b8'],
    series: [
      {
        name: '调拨状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: statuses.map((status) => ({
          name: statusText(status),
          value: transferRows.value.filter((row) => row.status === status).length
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

function formDate(value) {
  const text = formatDateTime(value)
  return text === '-' ? '' : text
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(async () => {
  await loadOptions()
  await loadTransfers()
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

.transfer-detail-alert {
  margin-top: 14px;
}

:deep(.transfer-detail-descriptions .el-descriptions__label) {
  width: 104px;
  min-width: 104px;
  white-space: nowrap;
}

:deep(.transfer-detail-descriptions .el-descriptions__content) {
  min-width: 170px;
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

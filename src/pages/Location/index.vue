<template>
  <div class="location-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="库位列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">库位总数</div>
              <div class="stat-value">{{ locationStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">空闲库位</div>
              <div class="stat-value">{{ locationStats.idle }}</div>
              <div class="stat-desc">可安排新商品入库</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">占用库位数</div>
              <div class="stat-value">{{ locationStats.occupied }}</div>
              <div class="stat-desc">已有商品库存</div>
            </div>
            <div class="stat-card danger">
              <div class="stat-label">停用库位</div>
              <div class="stat-value">{{ locationStats.disabled }}</div>
              <div class="stat-desc">基础状态为停用</div>
            </div>
          </div>

          <div class="table-toolbar">
            <div class="left-tools">
              <el-select v-model="query.warehouseId" placeholder="全部仓库" clearable class="warehouse-select" @change="handleImmediateSearch">
                <el-option v-for="wh in warehouseList" :key="wh.id" :label="wh.warehouseName" :value="wh.id" />
              </el-select>

              <el-radio-group v-model="activeStatusTab" @change="handleStatusTabChange" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="normal">正常</el-radio-button>
                <el-radio-button value="disabled">停用</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索库位名称/编码/仓库"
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
                高级筛选                <el-tag v-if="advancedFilterCount" size="small" type="primary" effect="plain">
                  {{ advancedFilterCount }}
                </el-tag>
              </el-button>
              <el-button @click="handleResetFilters">重置</el-button>
            </div>

            <div class="right-tools">
              <el-button @click="loadLocations">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('location:add')">
                <el-icon><Plus /></el-icon>
                新增库位
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.occupancyStatus" placeholder="库位状态" clearable>
              <el-option v-for="item in occupancyOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-input v-model="query.productSearch" placeholder="搜索占用商品/SKU" clearable class="product-input" @keyup.enter="handleImmediateSearch" />
            <el-input-number v-model="query.minStock" :min="0" placeholder="最低库存" controls-position="right" />
            <el-input-number v-model="query.maxStock" :min="0" placeholder="最高库存" controls-position="right" />
            <el-date-picker
              v-model="query.flowRange"
              type="daterange"
              range-separator="至" start-placeholder="最近变动开始" end-placeholder="最近变动结束" value-format="YYYY-MM-DD"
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
            <el-table-column prop="locationCode" label="库位编码" width="130" />
            <el-table-column prop="locationName" label="库位名称" min-width="160" show-overflow-tooltip />
            <el-table-column prop="locationType" label="类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ row.locationType || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="areaCode" label="区域" width="90" align="center" />
            <el-table-column prop="warehouseName" label="所属仓库" min-width="150" show-overflow-tooltip />
            <el-table-column prop="occupancyStatus" label="库位状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="occupancyTagType(row.occupancyStatus)" size="small" effect="plain">
                  {{ row.occupancyStatus || '-' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="productName" label="占用商品" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ row.productName || '未占' }}</template>
            </el-table-column>
            <el-table-column prop="skuCode" label="SKU" width="120" show-overflow-tooltip>
              <template #default="{ row }">{{ row.skuCode || '-' }}</template>
            </el-table-column>
            <el-table-column prop="stockNum" label="库存数量" width="100" align="right" />
            <el-table-column prop="lockedNum" label="锁定" width="90" align="right" />
            <el-table-column prop="availableNum" label="可用" width="90" align="right" />
            <el-table-column label="最近变动" width="160" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastFlowTime) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="基础状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="Number(row.status) === 1 ? 'success' : 'danger'" size="small">
                  {{ Number(row.status) === 1 ? '正常' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleView(row)" v-if="hasPermission('location:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="handleEdit(row)" v-if="hasPermission('location:edit')">
                  编辑
                </el-button>
                <el-dropdown v-if="hasLocationMorePermission" @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="toggle" v-if="hasPermission('location:edit')">
                        {{ Number(row.status) === 1 ? '停用' : '启用' }}
                      </el-dropdown-item>
                      <el-dropdown-item command="delete" v-if="hasPermission('location:delete')" divided>
                        删除
                      </el-dropdown-item>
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

        <el-tab-pane label="库位分析" name="analysis" v-if="hasPermission('location:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>库位使用率</span>
              <strong>{{ formatPercent(locationStats.usageRate) }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">库位状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">仓库库位与库存对比</div>
              <div ref="warehouseChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('location:view')"
      type="location"
      filename="库位列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '新增库位' : '编辑库位'"
      width="560px"
      destroy-on-close
      @close="handleDialogClose"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" status-icon>
        <el-form-item label="所属仓库" prop="warehouseId">
          <el-select v-model="form.warehouseId" placeholder="请选择仓库" style="width: 100%">
            <el-option v-for="wh in warehouseList" :key="wh.id" :label="wh.warehouseName" :value="wh.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="库位编码" prop="locationCode">
          <el-input v-model="form.locationCode" placeholder="请输入唯一库位编码" clearable />
        </el-form-item>
        <el-form-item label="库位名称" prop="locationName">
          <el-input v-model="form.locationName" placeholder="请输入库位名称" clearable />
        </el-form-item>
        <el-form-item label="库位类型" prop="locationType">
          <el-select v-model="form.locationType" placeholder="请选择库位类型" clearable style="width: 100%">
            <el-option label="普通" value="普通" />
            <el-option label="拣货" value="拣货" />
            <el-option label="暂存" value="暂存" />
            <el-option label="退货" value="退货" />
          </el-select>
        </el-form-item>
        <el-form-item label="库位结构">
          <div class="form-inline">
            <el-input v-model="form.areaCode" placeholder="区域" clearable />
            <el-input v-model="form.aisleCode" placeholder="巷道" clearable />
          </div>
          <div class="form-inline form-inline-second">
            <el-input v-model="form.shelfCode" placeholder="货架" clearable />
            <el-input v-model="form.binCode" placeholder="货格" clearable />
          </div>
        </el-form-item>
        <el-form-item label="允许混放">
          <el-switch
            v-model="form.allowMixedProduct"
            :active-value="1"
            :inactive-value="0"
            active-text="是" inactive-text="否"
          />
        </el-form-item>
        <el-form-item label="排序号" prop="sortNo">
          <el-input-number v-model="form.sortNo" :min="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="请输入备" />
        </el-form-item>
        <el-form-item label="库位状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio-button :value="1">正常</el-radio-button>
            <el-radio-button :value="0">停用</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit" :loading="submitLoading">确定</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialogVisible" title="库位详情" width="720px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="库位编码">{{ viewForm.locationCode }}</el-descriptions-item>
        <el-descriptions-item label="库位名称">{{ viewForm.locationName }}</el-descriptions-item>
        <el-descriptions-item label="库位类型">{{ viewForm.locationType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="区域">{{ viewForm.areaCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="巷道">{{ viewForm.aisleCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="货架">{{ viewForm.shelfCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="货格">{{ viewForm.binCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="允许混放">{{ Number(viewForm.allowMixedProduct) === 1 ? '是' : '否' }}</el-descriptions-item>
        <el-descriptions-item label="所属仓库">{{ viewForm.warehouseName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="库位状态">{{ viewForm.occupancyStatus || '-' }}</el-descriptions-item>
        <el-descriptions-item label="占用商品">{{ viewForm.productName || '未占' }}</el-descriptions-item>
        <el-descriptions-item label="SKU">{{ viewForm.skuCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="库存数量">{{ viewForm.stockNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="可用库存">{{ viewForm.availableNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="锁定库存">{{ viewForm.lockedNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="累计入库">{{ viewForm.inboundTotal || 0 }}</el-descriptions-item>
        <el-descriptions-item label="累计出库">{{ viewForm.outboundTotal || 0 }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewForm.remark || '-' }}</el-descriptions-item>
        <el-descriptions-item label="最近变">{{ formatDateTime(viewForm.lastFlowTime) }}</el-descriptions-item>
        <el-descriptions-item label="基础状态">
          <el-tag :type="Number(viewForm.status) === 1 ? 'success' : 'danger'" size="small">
            {{ Number(viewForm.status) === 1 ? '正常' : '停用' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="更新时间">{{ formatDateTime(viewForm.updateTime) }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="viewDialogVisible = false">关闭</el-button>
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
import { addLocation, deleteLocation, getLocationById, getLocationList, updateLocation } from '../../api/location.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const activeStatusTab = ref('all')
const advancedVisible = ref(false)
const loading = ref(false)
const locationRows = ref([])
const warehouseList = ref([])
const searchTimer = ref(null)
const formRef = ref(null)
const statusChartRef = ref(null)
const warehouseChartRef = ref(null)
let statusChartInstance = null
let warehouseChartInstance = null

const statusMapping = {
  all: '',
  normal: 1,
  disabled: 0
}

const occupancyOptions = ['空闲', '占用', '有锁定', '停用']

const query = reactive({
  warehouseId: '',
  search: '',
  occupancyStatus: '',
  productSearch: '',
  minStock: null,
  maxStock: null,
  flowRange: []
})

const pagination = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const dialogVisible = ref(false)
const viewDialogVisible = ref(false)
const dialogType = ref('add')
const submitLoading = ref(false)

const form = reactive({
  id: 0,
  warehouseId: '',
  locationCode: '',
  locationName: '',
  locationType: '',
  areaCode: '',
  aisleCode: '',
  shelfCode: '',
  binCode: '',
  allowMixedProduct: 0,
  sortNo: 0,
  remark: '',
  status: 1
})

const viewForm = reactive({
  id: 0,
  warehouseId: '',
  warehouseName: '',
  locationCode: '',
  locationName: '',
  locationType: '',
  areaCode: '',
  aisleCode: '',
  shelfCode: '',
  binCode: '',
  allowMixedProduct: 0,
  sortNo: 0,
  remark: '',
  status: 1,
  productName: '',
  skuCode: '',
  stockNum: 0,
  lockedNum: 0,
  availableNum: 0,
  inboundTotal: 0,
  outboundTotal: 0,
  lastFlowTime: '',
  occupancyStatus: '',
  updateTime: ''
})

const rules = reactive({
  warehouseId: [{ required: true, message: '请选择所属仓库', trigger: 'change' }],
  locationCode: [{ required: true, message: '请输入库位编码', trigger: 'blur' }],
  locationName: [{ required: true, message: '请输入库位名称', trigger: 'blur' }]
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const hasLocationMorePermission = computed(() => {
  return hasPermission('location:edit') || hasPermission('location:delete')
})

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return locationRows.value.slice(start, start + pagination.pageSize)
})

const locationStats = computed(() => {
  const rows = locationRows.value
  const idle = rows.filter((row) => row.occupancyStatus === '空闲').length
  const occupied = rows.filter((row) => row.occupancyStatus === '占用' || row.occupancyStatus === '有锁定').length

  return {
    total: rows.length,
    idle,
    occupied,
    usageRate: rows.length ? occupied / rows.length : 0,
    lockedLocations: rows.filter((row) => row.occupancyStatus === '有锁定').length,
    disabled: rows.filter((row) => Number(row.status) === 0 || row.occupancyStatus === '停用').length,
    stock: rows.reduce((sum, row) => sum + numberValue(row.stockNum), 0),
    locked: rows.reduce((sum, row) => sum + numberValue(row.lockedNum), 0)
  }
})

const warehouseAnalysisData = computed(() => {
  const group = new Map()
  locationRows.value.forEach((row) => {
    const key = row.warehouseName || '未指定仓'
    const item = group.get(key) || {
      name: key,
      idle: 0,
      occupied: 0,
      lockedLocations: 0,
      stock: 0,
      lockedStock: 0,
      available: 0
    }

    if (row.occupancyStatus === '空闲') item.idle += 1
    if (row.occupancyStatus === '占用') item.occupied += 1
    if (row.occupancyStatus === '有锁定') item.lockedLocations += 1
    item.stock += numberValue(row.stockNum)
    item.lockedStock += numberValue(row.lockedNum)
    item.available += numberValue(row.availableNum)
    group.set(key, item)
  })

  return Array.from(group.values()).sort((a, b) => {
    const aLocationCount = a.idle + a.occupied + a.lockedLocations
    const bLocationCount = b.idle + b.occupied + b.lockedLocations
    return bLocationCount - aLocationCount
  })
})

const advancedFilterCount = computed(() => {
  return [
    query.occupancyStatus,
    query.productSearch,
    query.minStock !== null ? 'minStock' : '',
    query.maxStock !== null ? 'maxStock' : '',
    query.flowRange?.length ? 'range' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    warehouseId: query.warehouseId,
    search: query.search.trim(),
    status: statusMapping[activeStatusTab.value],
    occupancyStatus: query.occupancyStatus,
    productSearch: query.productSearch.trim(),
    minStock: query.minStock,
    maxStock: query.maxStock
  }

  if (query.flowRange?.length === 2) {
    params.flowStartDate = query.flowRange[0]
    params.flowEndDate = query.flowRange[1]
  }

  Object.keys(params).forEach((key) => {
    if (params[key] === '' || params[key] === undefined || params[key] === null) delete params[key]
  })

  return params
}

async function loadWarehouseList() {
  try {
    warehouseList.value = unwrap(await getWarehouseList())
  } catch (error) {
    console.error('加载仓库列表失败:', error)
  }
}

async function loadLocations() {
  loading.value = true
  try {
    const result = await getLocationList(buildQueryParams())
    locationRows.value = unwrap(result)
    pagination.total = locationRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载库位失败:', error)
    locationRows.value = []
    pagination.total = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(handleImmediateSearch, 300)
}

function handleImmediateSearch() {
  pagination.currentPage = 1
  loadLocations()
}

function handleStatusTabChange() {
  handleImmediateSearch()
}

function handleResetFilters() {
  activeStatusTab.value = 'all'
  Object.assign(query, {
    warehouseId: '',
    search: '',
    occupancyStatus: '',
    productSearch: '',
    minStock: null,
    maxStock: null,
    flowRange: []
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

function resetForm() {
  Object.assign(form, {
    id: 0,
    warehouseId: query.warehouseId || '',
    locationCode: '',
    locationName: '',
    locationType: '',
    areaCode: '',
    aisleCode: '',
    shelfCode: '',
    binCode: '',
    allowMixedProduct: 0,
    sortNo: 0,
    remark: '',
    status: 1
  })
}

function handleAdd() {
  dialogType.value = 'add'
  resetForm()
  dialogVisible.value = true
}

function handleEdit(row) {
  dialogType.value = 'edit'
  Object.assign(form, {
    id: row.id,
    warehouseId: row.warehouseId,
    locationCode: row.locationCode,
    locationName: row.locationName,
    locationType: row.locationType,
    areaCode: row.areaCode,
    aisleCode: row.aisleCode,
    shelfCode: row.shelfCode,
    binCode: row.binCode,
    allowMixedProduct: row.allowMixedProduct ?? 0,
    sortNo: row.sortNo ?? 0,
    remark: row.remark,
    status: row.status ?? 1
  })
  dialogVisible.value = true
}

function handleDialogClose() {
  formRef.value?.resetFields()
}

async function handleView(row) {
  try {
    const location = await getLocationById(row.id)
    Object.assign(viewForm, location?.data || location)
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取库位详情失败')
  }
}

function handleMoreCommand(command, row) {
  if (command === 'toggle') {
    handleToggleStatus(row)
  }
  if (command === 'delete') {
    handleDelete(row.id)
  }
}

async function handleToggleStatus(row) {
  try {
    await updateLocation({
      id: row.id,
      warehouseId: row.warehouseId,
      locationCode: row.locationCode,
      locationName: row.locationName,
      locationType: row.locationType,
      areaCode: row.areaCode,
      aisleCode: row.aisleCode,
      shelfCode: row.shelfCode,
      binCode: row.binCode,
      allowMixedProduct: row.allowMixedProduct ?? 0,
      sortNo: row.sortNo ?? 0,
      remark: row.remark,
      status: Number(row.status) === 1 ? 0 : 1
    })
      ElMessage.success(Number(row.status) === 1 ? '库位已停用' : '库位已启用')
    loadLocations()
  } catch {
    ElMessage.error('状态更新失败')
  }
}

function handleDelete(id) {
  ElMessageBox.confirm('确定要删除该库位吗？存在库存或锁定库存时后端会阻止删除。', '删除确认', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteLocation(id)
      ElMessage.success('删除成功')
      loadLocations()
    } catch {
      ElMessage.error('删除失败')
    }
  }).catch(() => {})
}

async function handleSubmit() {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogType.value === 'add') {
        await addLocation({ ...form })
        ElMessage.success('新增库位成功')
      } else {
        await updateLocation({ ...form })
        ElMessage.success('更新库位成功')
      }
      dialogVisible.value = false
      loadLocations()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增库位失败' : '更新库位失败')
    } finally {
      submitLoading.value = false
    }
  })
}

function renderCharts() {
  nextTick(() => {
    renderStatusChart()
    renderWarehouseChart()
  })
}

function renderStatusChart() {
  if (!statusChartRef.value) return
  if (!statusChartInstance) statusChartInstance = echarts.init(statusChartRef.value)
  const data = occupancyOptions.map((name) => ({
    name,
    value: locationRows.value.filter((row) => row.occupancyStatus === name).length
  }))

  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#22c55e', '#1677ff', '#f59e0b', '#94a3b8'],
    series: [
      {
        name: '库位状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data
      }
    ]
  }, true)
}

function renderWarehouseChart() {
  if (!warehouseChartRef.value) return
  if (!warehouseChartInstance) warehouseChartInstance = echarts.init(warehouseChartRef.value)
  const rows = warehouseAnalysisData.value

  warehouseChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const unit = ['库存数量', '锁定库存', '可用库存'].includes(item.seriesName) ? '件' : '个'
          return `${item.marker}${item.seriesName}: ${item.value}${unit}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { top: 0 },
    grid: { left: 42, right: 64, top: 48, bottom: 42, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.name),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        name: '库位数',
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '库存数量',
        axisLabel: { formatter: '{value}件' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '空闲',
        type: 'bar',
        stack: 'location',
        data: rows.map((item) => item.idle),
        barMaxWidth: 28,
        itemStyle: { color: '#22c55e' }
      },
      {
        name: '占用',
        type: 'bar',
        stack: 'location',
        data: rows.map((item) => item.occupied),
        barMaxWidth: 28,
        itemStyle: { color: '#1677ff' }
      },
      {
        name: '有锁定',
        type: 'bar',
        stack: 'location',
        data: rows.map((item) => item.lockedLocations),
        barMaxWidth: 28,
        itemStyle: { color: '#f59e0b' }
      },
      {
        name: '库存数量',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.stock),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#ef4444' },
        lineStyle: { color: '#ef4444', width: 2 }
      },
      {
        name: '锁定库存',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.lockedStock),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#8b5cf6' },
        lineStyle: { color: '#8b5cf6', width: 2 }
      },
      {
        name: '可用库存',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => item.available),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#06b6d4' },
        lineStyle: { color: '#06b6d4', width: 2 }
      }
    ]
  }, true)
}

function resizeCharts() {
  statusChartInstance?.resize()
  warehouseChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatPercent(value) {
  return `${(numberValue(value) * 100).toFixed(1)}%`
}

function occupancyTagType(status) {
  if (status === '空闲') return 'success'
  if (status === '占用') return 'primary'
  if (status === '有锁定') return 'warning'
  return 'info'
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(async () => {
  await loadWarehouseList()
  loadLocations()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  statusChartInstance?.dispose()
  warehouseChartInstance?.dispose()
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

.stat-card.danger .stat-value {
  color: #ef4444;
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

.warehouse-select {
  width: 210px;
}

.search-input {
  width: 320px;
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
  width: 150px;
}

.advanced-panel :deep(.el-input-number) {
  width: 150px;
}

.product-input {
  width: 190px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

.analysis-summary {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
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
  font-weight: 700;
}

.analysis-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.25fr);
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

.form-inline {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  width: 100%;
}

.form-inline-second {
  margin-top: 10px;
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

  .warehouse-select,
  .search-input,
  .product-input {
    width: 100%;
  }

  .advanced-panel :deep(.el-select),
  .advanced-panel :deep(.el-date-editor),
  .advanced-panel :deep(.el-input-number) {
    width: 100%;
  }
}
</style>

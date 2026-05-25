<template>
  <div class="warehouse-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="仓库列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">仓库总数</div>
              <div class="stat-value">{{ warehouseStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">库存总量</div>
              <div class="stat-value">{{ warehouseStats.stock }}</div>
              <div class="stat-desc">实时库存台账</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">锁定库存</div>
              <div class="stat-value">{{ warehouseStats.locked }}</div>
              <div class="stat-desc">待出库或占用库存</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">库位总数</div>
              <div class="stat-value">{{ warehouseStats.locations }}</div>
              <div class="stat-desc">基础库位规模</div>
            </div>
          </div>

          <div class="table-toolbar">
            <div class="left-tools">
              <el-radio-group v-model="activeStatusTab" @change="handleStatusTabChange" class="status-filter">
                <el-radio-button value="all">全部</el-radio-button>
                <el-radio-button value="normal">正常</el-radio-button>
                <el-radio-button value="disabled">停用</el-radio-button>
              </el-radio-group>

              <el-input
                v-model="query.search"
                placeholder="搜索仓库名称/编码/地址"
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
              <el-button @click="loadWarehouses">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('warehouse:add')">
                <el-icon><Plus /></el-icon>
                新增仓库
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.inventoryStatus" placeholder="库存状态" clearable>
              <el-option v-for="item in inventoryStatusOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-input-number v-model="query.minStock" :min="0" placeholder="最低库存" controls-position="right" />
            <el-input-number v-model="query.maxStock" :min="0" placeholder="最高库存" controls-position="right" />
            <el-input-number v-model="query.minLocationCount" :min="0" placeholder="最少库位" controls-position="right" />
            <el-input-number v-model="query.maxLocationCount" :min="0" placeholder="最多库位" controls-position="right" />
            <el-date-picker
              v-model="query.flowRange"
              type="daterange"
              range-separator="至" start-placeholder="最近业务开始" end-placeholder="最近业务结束" value-format="YYYY-MM-DD"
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
            <el-table-column prop="warehouseCode" label="仓库编码" width="130" />
            <el-table-column prop="warehouseName" label="仓库名称" min-width="160" show-overflow-tooltip />
            <el-table-column prop="warehouseType" label="类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ row.warehouseType || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="locationCount" label="库位数" width="90" align="center" />
            <el-table-column prop="occupiedLocationCount" label="占用库位数" width="100" align="center" />
            <el-table-column prop="productSkuCount" label="商品种类" width="100" align="center" />
            <el-table-column prop="stockNum" label="库存总量" width="110" align="right" />
            <el-table-column prop="lockedNum" label="锁定库存" width="110" align="right" />
            <el-table-column prop="availableNum" label="可用库存" width="110" align="right" />
            <el-table-column prop="inventoryStatus" label="库存状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="inventoryStatusTagType(row.inventoryStatus)" size="small" effect="plain">
                  {{ row.inventoryStatus || '-' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最近业务时间" width="160" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastFlowTime) }}</template>
            </el-table-column>
            <el-table-column prop="address" label="地址" min-width="180" show-overflow-tooltip />
            <el-table-column prop="contactPerson" label="负责人" width="100" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="Number(row.status) === 1 ? 'success' : 'danger'" size="small">
                  {{ Number(row.status) === 1 ? '正常' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleView(row)" v-if="hasPermission('warehouse:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="handleEdit(row)" v-if="hasPermission('warehouse:edit')">
                  编辑
                </el-button>
                <el-dropdown v-if="hasWarehouseMorePermission" @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="toggle" v-if="hasPermission('warehouse:edit')">
                        {{ Number(row.status) === 1 ? '停用' : '启用' }}
                      </el-dropdown-item>
                      <el-dropdown-item command="delete" v-if="hasPermission('warehouse:delete')" divided>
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

        <el-tab-pane label="仓储分析" name="analysis" v-if="hasPermission('warehouse:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>可用库存</span>
              <strong>{{ warehouseStats.available }}</strong>
            </div>
            <div class="summary-item">
              <span>累计入库</span>
              <strong>{{ warehouseStats.inbound }}</strong>
            </div>
            <div class="summary-item">
              <span>累计出库</span>
              <strong>{{ warehouseStats.outbound }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">仓库库存分布</div>
              <div ref="stockChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">累计出入库</div>
              <div ref="locationChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('warehouse:view')"
      type="warehouse"
      filename="仓库列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '新增仓库' : '编辑仓库'"
      width="560px"
      destroy-on-close
      @close="handleDialogClose"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" status-icon>
        <el-form-item v-if="dialogType === 'edit'" label="仓库编码" prop="warehouseCode">
          <el-input v-model="form.warehouseCode" disabled />
        </el-form-item>
        <el-form-item label="仓库名称" prop="warehouseName">
          <el-input v-model="form.warehouseName" placeholder="请输入仓库名称" clearable />
        </el-form-item>
        <el-form-item label="仓库类型" prop="warehouseType">
          <el-select v-model="form.warehouseType" placeholder="请选择仓库类型" clearable style="width: 100%">
            <el-option label="主仓" value="主仓" />
            <el-option label="区域仓" value="区域" />
            <el-option label="退货仓" value="退货仓" />
            <el-option label="暂存仓" value="暂存" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人" prop="contactPerson">
          <el-input v-model="form.contactPerson" placeholder="请输入负责人" clearable />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="form.contactPhone" placeholder="请输入联系电话" clearable />
        </el-form-item>
        <el-form-item label="面积/容量">
          <div class="form-inline">
            <el-input-number v-model="form.areaSize" :min="0" :precision="2" controls-position="right" placeholder="面积" />
            <el-input-number v-model="form.capacity" :min="0" controls-position="right" placeholder="容量" />
          </div>
        </el-form-item>
        <el-form-item label="排序号" prop="sortNo">
          <el-input-number v-model="form.sortNo" :min="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="form.address" type="textarea" :rows="3" placeholder="请输入仓库详细地址" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="请输入备" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="正常" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit" :loading="submitLoading">确定</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialogVisible" title="仓库详情" width="720px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="仓库编码">{{ viewForm.warehouseCode }}</el-descriptions-item>
        <el-descriptions-item label="仓库名称">{{ viewForm.warehouseName }}</el-descriptions-item>
        <el-descriptions-item label="仓库类型">{{ viewForm.warehouseType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="负责">{{ viewForm.contactPerson || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ viewForm.contactPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="面积">{{ viewForm.areaSize || '-' }}</el-descriptions-item>
        <el-descriptions-item label="容量">{{ viewForm.capacity || '-' }}</el-descriptions-item>
        <el-descriptions-item label="库位">{{ viewForm.locationCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="占用库位数">{{ viewForm.occupiedLocationCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="库存总量">{{ viewForm.stockNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="可用库存">{{ viewForm.availableNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="锁定库存">{{ viewForm.lockedNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="商品种类">{{ viewForm.productSkuCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="库存状态">{{ viewForm.inventoryStatus || '-' }}</el-descriptions-item>
        <el-descriptions-item label="最近业">{{ formatDateTime(viewForm.lastFlowTime) }}</el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ viewForm.address || '-' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewForm.remark || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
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
import { getWarehouseList, addWarehouse, updateWarehouse, deleteWarehouse, getWarehouseById } from '../../api/warehouse.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const activeStatusTab = ref('all')
const advancedVisible = ref(false)
const loading = ref(false)
const warehouseRows = ref([])
const searchTimer = ref(null)
const formRef = ref(null)
const stockChartRef = ref(null)
const locationChartRef = ref(null)
let stockChartInstance = null
let locationChartInstance = null

const statusMapping = {
  all: '',
  normal: 1,
  disabled: 0
}

const inventoryStatusOptions = ['有库存', '有锁定', '空仓']

const query = reactive({
  search: '',
  inventoryStatus: '',
  minStock: null,
  maxStock: null,
  minLocationCount: null,
  maxLocationCount: null,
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
  warehouseCode: '',
  warehouseName: '',
  warehouseType: '',
  address: '',
  contactPerson: '',
  contactPhone: '',
  areaSize: null,
  capacity: null,
  sortNo: 0,
  remark: '',
  status: 1
})

const viewForm = reactive({
  id: 0,
  warehouseCode: '',
  warehouseName: '',
  warehouseType: '',
  address: '',
  contactPerson: '',
  contactPhone: '',
  areaSize: null,
  capacity: null,
  sortNo: 0,
  remark: '',
  status: 1,
  createTime: '',
  updateTime: '',
  locationCount: 0,
  activeLocationCount: 0,
  occupiedLocationCount: 0,
  inventoryRecordCount: 0,
  productSkuCount: 0,
  stockNum: 0,
  lockedNum: 0,
  availableNum: 0,
  inboundTotal: 0,
  outboundTotal: 0,
  lastFlowTime: '',
  inventoryStatus: ''
})

const rules = reactive({
  warehouseName: [{ required: true, message: '请输入仓库名', trigger: 'blur' }]
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const hasWarehouseMorePermission = computed(() => {
  return hasPermission('warehouse:edit') || hasPermission('warehouse:delete')
})

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return warehouseRows.value.slice(start, start + pagination.pageSize)
})

const analysisTableData = computed(() => {
  return [...warehouseRows.value].sort((a, b) => numberValue(b.stockNum) - numberValue(a.stockNum))
})

const warehouseStats = computed(() => {
  const rows = warehouseRows.value
  return {
    total: rows.length,
    stock: rows.reduce((sum, row) => sum + numberValue(row.stockNum), 0),
    locked: rows.reduce((sum, row) => sum + numberValue(row.lockedNum), 0),
    available: rows.reduce((sum, row) => sum + numberValue(row.availableNum), 0),
    locations: rows.reduce((sum, row) => sum + numberValue(row.locationCount), 0),
    inbound: rows.reduce((sum, row) => sum + numberValue(row.inboundTotal), 0),
    outbound: rows.reduce((sum, row) => sum + numberValue(row.outboundTotal), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.inventoryStatus,
    query.minStock !== null ? 'minStock' : '',
    query.maxStock !== null ? 'maxStock' : '',
    query.minLocationCount !== null ? 'minLocationCount' : '',
    query.maxLocationCount !== null ? 'maxLocationCount' : '',
    query.flowRange?.length ? 'range' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: statusMapping[activeStatusTab.value],
    inventoryStatus: query.inventoryStatus,
    minStock: query.minStock,
    maxStock: query.maxStock,
    minLocationCount: query.minLocationCount,
    maxLocationCount: query.maxLocationCount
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

async function loadWarehouses() {
  loading.value = true
  try {
    const result = await getWarehouseList(buildQueryParams())
    warehouseRows.value = unwrap(result)
    pagination.total = warehouseRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载仓库失败:', error)
    warehouseRows.value = []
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
  loadWarehouses()
}

function handleStatusTabChange() {
  handleImmediateSearch()
}

function handleResetFilters() {
  activeStatusTab.value = 'all'
  Object.assign(query, {
    search: '',
    inventoryStatus: '',
    minStock: null,
    maxStock: null,
    minLocationCount: null,
    maxLocationCount: null,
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
    warehouseCode: '',
    warehouseName: '',
    warehouseType: '',
    address: '',
    contactPerson: '',
    contactPhone: '',
    areaSize: null,
    capacity: null,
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
    warehouseCode: row.warehouseCode,
    warehouseName: row.warehouseName,
    warehouseType: row.warehouseType,
    address: row.address,
    contactPerson: row.contactPerson,
    contactPhone: row.contactPhone,
    areaSize: row.areaSize,
    capacity: row.capacity,
    sortNo: row.sortNo ?? 0,
    remark: row.remark,
    status: Number(row.status ?? 1)
  })
  dialogVisible.value = true
}

function handleDialogClose() {
  formRef.value?.resetFields()
}

async function handleView(row) {
  try {
    const warehouse = await getWarehouseById(row.id)
    Object.assign(viewForm, warehouse?.data || warehouse)
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取仓库详情失败')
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
    await updateWarehouse({
      id: row.id,
      warehouseCode: row.warehouseCode,
      warehouseName: row.warehouseName,
      warehouseType: row.warehouseType,
      address: row.address,
      contactPerson: row.contactPerson,
      contactPhone: row.contactPhone,
      areaSize: row.areaSize,
      capacity: row.capacity,
      sortNo: row.sortNo ?? 0,
      remark: row.remark,
      status: Number(row.status) === 1 ? 0 : 1
    })
    ElMessage.success(Number(row.status) === 1 ? '仓库已停用' : '仓库已启用')
    loadWarehouses()
  } catch {
    ElMessage.error('状态更新失败')
  }
}

function handleDelete(id) {
  ElMessageBox.confirm('确定要删除该仓库吗？存在库存或库位时后端会阻止删除。', '删除确认', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteWarehouse(id)
      ElMessage.success('删除成功')
      loadWarehouses()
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
      const payload = {
        id: form.id,
        warehouseCode: form.warehouseCode,
        warehouseName: form.warehouseName,
        warehouseType: form.warehouseType,
        address: form.address,
        contactPerson: form.contactPerson,
        contactPhone: form.contactPhone,
        areaSize: form.areaSize,
        capacity: form.capacity,
        sortNo: form.sortNo,
        remark: form.remark,
        status: form.status
      }

      if (dialogType.value === 'add') {
        delete payload.warehouseCode
        await addWarehouse(payload)
        ElMessage.success('新增仓库成功')
      } else {
        await updateWarehouse(payload)
        ElMessage.success('更新仓库成功')
      }
      dialogVisible.value = false
      loadWarehouses()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增仓库失败' : '更新仓库失败')
    } finally {
      submitLoading.value = false
    }
  })
}

function renderCharts() {
  nextTick(() => {
    renderStockChart()
    renderLocationChart()
  })
}

function renderStockChart() {
  if (!stockChartRef.value) return
  if (!stockChartInstance) stockChartInstance = echarts.init(stockChartRef.value)
  const rows = analysisTableData.value

  stockChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => {
          const unit = ['库位数', '占用库位数'].includes(item.seriesName) ? '个' : ''
          return `${item.marker}${item.seriesName}: ${item.value}${unit}`
        })
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { top: 0 },
    grid: { left: 48, right: 64, top: 48, bottom: 42, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.warehouseName || '-'),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        name: '库存数量',
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        name: '库位数',
        axisLabel: { formatter: '{value}个' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '可用库存',
        type: 'bar',
        data: rows.map((item) => numberValue(item.availableNum)),
        barMaxWidth: 24,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '锁定库存',
        type: 'bar',
        data: rows.map((item) => numberValue(item.lockedNum)),
        barMaxWidth: 24,
        itemStyle: { color: '#f59e0b', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '库位数',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => numberValue(item.locationCount)),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#22c55e' },
        lineStyle: { color: '#22c55e', width: 2 }
      },
      {
        name: '占用库位数',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => numberValue(item.occupiedLocationCount)),
        smooth: true,
        symbolSize: 8,
        itemStyle: { color: '#ef4444' },
        lineStyle: { color: '#ef4444', width: 2 }
      }
    ]
  }, true)
}

function renderLocationChart() {
  if (!locationChartRef.value) return
  if (!locationChartInstance) locationChartInstance = echarts.init(locationChartRef.value)
  const rows = analysisTableData.value

  locationChartInstance.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 48, right: 24, top: 48, bottom: 42, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.warehouseName || '-'),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
    },
    series: [
      {
        name: '累计入库',
        type: 'bar',
        data: rows.map((item) => numberValue(item.inboundTotal)),
        barMaxWidth: 24,
        itemStyle: { color: '#22c55e', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '累计出库',
        type: 'bar',
        data: rows.map((item) => numberValue(item.outboundTotal)),
        barMaxWidth: 24,
        itemStyle: { color: '#ef4444', borderRadius: [4, 4, 0, 0] }
      }
    ]
  }, true)
}

function resizeCharts() {
  stockChartInstance?.resize()
  locationChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function inventoryStatusTagType(status) {
  if (status === '有库') return 'success'
  if (status === '有锁') return 'warning'
  return 'info'
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(() => {
  loadWarehouses()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  stockChartInstance?.dispose()
  locationChartInstance?.dispose()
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
  .advanced-panel :deep(.el-date-editor),
  .advanced-panel :deep(.el-input-number) {
    width: 100%;
  }
}
</style>

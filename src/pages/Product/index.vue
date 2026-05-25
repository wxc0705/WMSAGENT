<template>
  <div class="product-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="商品信息列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">商品总数</div>
              <div class="stat-value">{{ productStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">可用库存</div>
              <div class="stat-value">{{ productStats.available }}</div>
              <div class="stat-desc">库存台账实时数量</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">低库存商品</div>
              <div class="stat-value">{{ productStats.lowStock }}</div>
              <div class="stat-desc">可用库存低于安全库存</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">库存成本估算</div>
              <div class="stat-value">{{ formatCurrency(productStats.costValue) }}</div>
              <div class="stat-desc">参考采购价 * 库存量</div>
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
                placeholder="搜索商品名称/SKU/规格/备注"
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
              <el-button @click="loadProducts">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('product:add')">
                <el-icon><Plus /></el-icon>
                新增商品
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.stockStatus" placeholder="库存状态" clearable>
              <el-option v-for="item in stockStatusOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-select v-model="query.unit" placeholder="单位" clearable>
              <el-option v-for="item in unitOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-input-number v-model="query.minStock" :min="0" placeholder="最低库存" controls-position="right" />
            <el-input-number v-model="query.maxStock" :min="0" placeholder="最高库存" controls-position="right" />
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
            <el-table-column prop="skuCode" label="SKU编码" width="130" />
            <el-table-column prop="barcode" label="条码" width="130" show-overflow-tooltip />
            <el-table-column prop="productName" label="商品名称" min-width="180" show-overflow-tooltip />
            <el-table-column prop="categoryName" label="分类" width="110" show-overflow-tooltip />
            <el-table-column prop="brandName" label="品牌" width="110" show-overflow-tooltip />
            <el-table-column prop="spec" label="规格" min-width="130" show-overflow-tooltip />
            <el-table-column prop="unit" label="单位" width="80" align="center">
              <template #default="{ row }">
                <el-tag size="small" type="info" effect="plain">{{ row.unit || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="purchasePrice" label="采购价" width="100" align="right">
              <template #default="{ row }">{{ formatCurrency(row.purchasePrice) }}</template>
            </el-table-column>
            <el-table-column prop="salePrice" label="销售价" width="100" align="right">
              <template #default="{ row }">{{ formatCurrency(row.salePrice) }}</template>
            </el-table-column>
            <el-table-column prop="safeStock" label="安全库存" width="100" align="right" />
            <el-table-column prop="stockNum" label="库存总量" width="100" align="right" />
            <el-table-column prop="availableNum" label="可用库存" width="100" align="right" />
            <el-table-column prop="stockStatus" label="库存状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="stockStatusTagType(row.stockStatus)" size="small" effect="plain">
                  {{ row.stockStatus || '-' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最近业务时间" width="160" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastFlowTime) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip />
            <el-table-column label="操作" width="170" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleView(row)" v-if="hasPermission('product:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="handleEdit(row)" v-if="hasPermission('product:edit')">
                  编辑
                </el-button>
                <el-dropdown v-if="hasProductMorePermission" @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="toggle" v-if="hasPermission('product:edit')">
                        {{ Number(row.status) === 1 ? '停用' : '启用' }}
                      </el-dropdown-item>
                      <el-dropdown-item command="delete" v-if="hasPermission('product:delete')" divided>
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

        <el-tab-pane label="库存结构分析" name="analysis" v-if="hasPermission('product:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>累计入库</span>
              <strong>{{ productStats.inbound }}</strong>
            </div>
            <div class="summary-item">
              <span>累计出库</span>
              <strong>{{ productStats.outbound }}</strong>
            </div>
            <div class="summary-item">
              <span>锁定库存</span>
              <strong>{{ productStats.locked }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">商品库存与安全线排行</div>
              <div ref="stockChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">库存状态分布</div>
              <div ref="statusChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('product:view')"
      type="product"
      filename="商品列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '新增商品' : '编辑商品'"
      width="640px"
      destroy-on-close
      @close="handleDialogClose"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" status-icon>
        <el-form-item label="SKU编码" prop="skuCode">
          <el-input v-model="form.skuCode" placeholder="请输入唯一SKU编码" clearable />
        </el-form-item>
        <el-form-item label="条码" prop="barcode">
          <el-input v-model="form.barcode" placeholder="请输入商品条码" clearable />
        </el-form-item>
        <el-form-item label="商品名称" prop="productName">
          <el-input v-model="form.productName" placeholder="请输入商品名称" clearable />
        </el-form-item>
        <el-form-item label="分类" prop="categoryName">
          <el-input v-model="form.categoryName" placeholder="请输入商品分布" clearable />
        </el-form-item>
        <el-form-item label="品牌" prop="brandName">
          <el-input v-model="form.brandName" placeholder="请输入品牌名称" clearable />
        </el-form-item>
        <el-form-item label="规格" prop="spec">
          <el-input v-model="form.spec" placeholder="例如 0.5mm/黑色/20g/500ml" clearable />
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model="form.unit" placeholder="例如 件、箱、盒" clearable />
        </el-form-item>
        <el-form-item label="参考采购价" prop="purchasePrice">
          <el-input-number v-model="form.purchasePrice" :min="0" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="建议售价" prop="salePrice">
          <el-input-number v-model="form.salePrice" :min="0" :precision="2" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="安全库存" prop="safeStock">
          <el-input-number v-model="form.safeStock" :min="0" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="正常" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="请输入备注信" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit" :loading="submitLoading">确定</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialogVisible" title="商品详情" width="760px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="SKU编码">{{ viewForm.skuCode }}</el-descriptions-item>
        <el-descriptions-item label="条码">{{ viewForm.barcode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="商品名称">{{ viewForm.productName }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ viewForm.categoryName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="品牌">{{ viewForm.brandName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="规格">{{ viewForm.spec || '-' }}</el-descriptions-item>
        <el-descriptions-item label="单位">{{ viewForm.unit || '-' }}</el-descriptions-item>
        <el-descriptions-item label="参考采购价">{{ formatCurrency(viewForm.purchasePrice) }}</el-descriptions-item>
        <el-descriptions-item label="建议售价">{{ formatCurrency(viewForm.salePrice) }}</el-descriptions-item>
        <el-descriptions-item label="安全库存">{{ viewForm.safeStock || 0 }}</el-descriptions-item>
        <el-descriptions-item label="库存状态">{{ viewForm.stockStatus || '-' }}</el-descriptions-item>
        <el-descriptions-item label="库存总量">{{ viewForm.stockNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="可用库存">{{ viewForm.availableNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="锁定库存">{{ viewForm.lockedNum || 0 }}</el-descriptions-item>
        <el-descriptions-item label="覆盖仓库">{{ viewForm.warehouseCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="最近业">{{ formatDateTime(viewForm.lastFlowTime) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(viewForm.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ viewForm.remark || '-' }}</el-descriptions-item>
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
import { getProductList, addProduct, updateProduct, deleteProduct, getProductById } from '../../api/product.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const activeStatusTab = ref('all')
const advancedVisible = ref(false)
const loading = ref(false)
const productRows = ref([])
const searchTimer = ref(null)
const formRef = ref(null)
const stockChartRef = ref(null)
const statusChartRef = ref(null)
let stockChartInstance = null
let statusChartInstance = null

const statusMapping = {
  all: '',
  normal: 1,
  disabled: 0
}

const stockStatusOptions = ['正常', '低库存', '无库存', '有锁定', '停用']

const query = reactive({
  search: '',
  stockStatus: '',
  unit: '',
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

const emptyProduct = {
  id: 0,
  skuCode: '',
  barcode: '',
  productName: '',
  categoryName: '',
  brandName: '',
  spec: '',
  unit: '',
  salePrice: 0,
  purchasePrice: 0,
  safeStock: 0,
  status: 1,
  remark: ''
}

const form = reactive({ ...emptyProduct })
const viewForm = reactive({
  ...emptyProduct,
  createTime: '',
  updateTime: '',
  stockNum: 0,
  lockedNum: 0,
  availableNum: 0,
  warehouseCount: 0,
  locationCount: 0,
  inboundTotal: 0,
  outboundTotal: 0,
  lastFlowTime: '',
  stockStatus: ''
})

const rules = reactive({
  skuCode: [{ required: true, message: '请输入SKU编码', trigger: 'blur' }],
  productName: [{ required: true, message: '请输入商品名', trigger: 'blur' }],
  unit: [{ required: true, message: '请输入单', trigger: 'blur' }]
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const hasProductMorePermission = computed(() => {
  return hasPermission('product:edit') || hasPermission('product:delete')
})

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return productRows.value.slice(start, start + pagination.pageSize)
})

const unitOptions = computed(() => {
  return [...new Set(productRows.value.map((item) => item.unit).filter(Boolean))]
})

const productStats = computed(() => {
  const rows = productRows.value
  return {
    total: rows.length,
    available: rows.reduce((sum, row) => sum + numberValue(row.availableNum), 0),
    locked: rows.reduce((sum, row) => sum + numberValue(row.lockedNum), 0),
      lowStock: rows.filter((row) => row.stockStatus === '低库存' || row.stockStatus === '无库存').length,
    inbound: rows.reduce((sum, row) => sum + numberValue(row.inboundTotal), 0),
    outbound: rows.reduce((sum, row) => sum + numberValue(row.outboundTotal), 0),
    costValue: rows.reduce((sum, row) => sum + numberValue(row.purchasePrice) * numberValue(row.stockNum), 0)
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.stockStatus,
    query.unit,
    query.minStock !== null ? 'minStock' : '',
    query.maxStock !== null ? 'maxStock' : '',
    query.flowRange?.length ? 'range' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: statusMapping[activeStatusTab.value],
    stockStatus: query.stockStatus,
    unit: query.unit,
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

async function loadProducts() {
  loading.value = true
  try {
    const result = await getProductList(buildQueryParams())
    productRows.value = unwrap(result)
    pagination.total = productRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载商品失败:', error)
    productRows.value = []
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
  loadProducts()
}

function handleStatusTabChange() {
  handleImmediateSearch()
}

function handleResetFilters() {
  activeStatusTab.value = 'all'
  Object.assign(query, {
    search: '',
    stockStatus: '',
    unit: '',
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
  Object.assign(form, emptyProduct)
}

function handleAdd() {
  dialogType.value = 'add'
  resetForm()
  dialogVisible.value = true
}

function handleEdit(row) {
  dialogType.value = 'edit'
  Object.assign(form, {
    ...emptyProduct,
    ...row,
    salePrice: numberValue(row.salePrice),
    purchasePrice: numberValue(row.purchasePrice),
    safeStock: numberValue(row.safeStock),
    status: Number(row.status ?? 1)
  })
  dialogVisible.value = true
}

function handleDialogClose() {
  formRef.value?.resetFields()
}

async function handleView(row) {
  try {
    const product = await getProductById(row.id)
    Object.assign(viewForm, product?.data || product)
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取商品详情失败')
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
    await updateProduct({
      id: row.id,
      skuCode: row.skuCode,
      barcode: row.barcode,
      productName: row.productName,
      categoryName: row.categoryName,
      brandName: row.brandName,
      spec: row.spec,
      unit: row.unit,
      salePrice: row.salePrice,
      purchasePrice: row.purchasePrice,
      safeStock: row.safeStock,
      status: Number(row.status) === 1 ? 0 : 1,
      remark: row.remark
    })
      ElMessage.success(Number(row.status) === 1 ? '商品已停用' : '商品已启用')
    loadProducts()
  } catch {
    ElMessage.error('状态更新失败')
  }
}

function handleDelete(id) {
  ElMessageBox.confirm('确定删除该商品吗？已有库存或业务单据引用时后端会阻止删除', '删除确认', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteProduct(id)
      ElMessage.success('删除成功')
      loadProducts()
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
        skuCode: form.skuCode,
        barcode: form.barcode,
        productName: form.productName,
        categoryName: form.categoryName,
        brandName: form.brandName,
        spec: form.spec,
        unit: form.unit,
        salePrice: form.salePrice,
        purchasePrice: form.purchasePrice,
        safeStock: form.safeStock,
        status: form.status,
        remark: form.remark
      }
      if (dialogType.value === 'add') {
        await addProduct(payload)
        ElMessage.success('新增商品成功')
      } else {
        await updateProduct(payload)
        ElMessage.success('更新商品成功')
      }
      dialogVisible.value = false
      loadProducts()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增商品失败' : '更新商品失败')
    } finally {
      submitLoading.value = false
    }
  })
}

function renderCharts() {
  nextTick(() => {
    renderStockChart()
    renderStatusChart()
  })
}

function renderStockChart() {
  if (!stockChartRef.value) return
  if (!stockChartInstance) stockChartInstance = echarts.init(stockChartRef.value)
  const rows = [...productRows.value]
    .sort((a, b) => numberValue(b.stockNum) - numberValue(a.stockNum))
    .slice(0, 10)

  stockChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      formatter(params) {
        const title = params?.[0]?.axisValue || ''
        const lines = params.map((item) => `${item.marker}${item.seriesName}: ${item.value}`)
        return [title, ...lines].join('<br/>')
      }
    },
    legend: { top: 0 },
    grid: { left: 48, right: 24, top: 48, bottom: 48, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.productName || '-'),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
    },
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
        name: '安全库存',
        type: 'line',
        data: rows.map((item) => numberValue(item.safeStock)),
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
  const counts = stockStatusOptions.map((status) => ({
    name: status,
    value: productRows.value.filter((item) => item.stockStatus === status).length
  }))

  statusChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#22c55e', '#f59e0b', '#ef4444', '#1677ff', '#94a3b8'],
    series: [
      {
        name: '库存状态',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        label: { formatter: '{b}: {c}' },
        data: counts
      }
    ]
  }, true)
}

function resizeCharts() {
  stockChartInstance?.resize()
  statusChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return `¥${numberValue(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function stockStatusTagType(status) {
  if (status === '正常') return 'success'
  if (status === '低库存') return 'warning'
  if (status === '无库存') return 'danger'
  if (status === '有锁定') return 'primary'
  return 'info'
}

function productIssue(row) {
  if (row.stockStatus === '低库存') return '建议补货，当前可用库存低于安全库存'
  if (row.stockStatus === '无库存') return '暂无库存，采购后需及时入库'
  if (row.stockStatus === '有锁定') return '存在锁定库存，需关注待出库业务'
  if (row.stockStatus === '停用') return '商品已停用，不建议继续采购'
  return '库存状态正常'
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(() => {
  loadProducts()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  stockChartInstance?.dispose()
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

.advanced-panel :deep(.el-select),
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

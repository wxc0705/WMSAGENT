<template>
  <div class="supplier-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="供应商列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">供应商总数</div>
              <div class="stat-value">{{ supplierStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">正常合作</div>
              <div class="stat-value">{{ supplierStats.active }}</div>
              <div class="stat-desc">可继续采购</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">A级供应商</div>
              <div class="stat-value">{{ supplierStats.levelA }}</div>
              <div class="stat-desc">按采购金额评估</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">累计采购金额</div>
              <div class="stat-value">{{ formatCurrency(supplierStats.amount) }}</div>
              <div class="stat-desc">采购订单真实金额</div>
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
                placeholder="搜索供应商名称/编码/联系人/电话"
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
            </div>

            <div class="right-tools">
              <el-button @click="loadSuppliers">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('supplier:add')">
                <el-icon><Plus /></el-icon>
                新增供应商              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.supplierType" placeholder="供应商类型" clearable>
              <el-option v-for="item in supplierTypeOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-select v-model="query.supplierLevel" placeholder="供应商等级" clearable>
              <el-option v-for="item in supplierLevelOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-select v-model="query.settlementMethod" placeholder="结算方式" clearable>
              <el-option v-for="item in settlementOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-date-picker
              v-model="query.supplyRange"
              type="daterange"
              range-separator="至" start-placeholder="最近供货开始" end-placeholder="最近供货结束" value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              clearable
            />
            <el-button type="primary" @click="handleImmediateSearch">查询</el-button>
            <el-button @click="handleResetFilters">重置</el-button>
          </div>

          <el-table
            v-loading="loading"
            :data="pagedData"
            :header-cell-style="tableHeaderCellStyle"
            style="width: 100%"
            border
            stripe
          >
            <el-table-column prop="supplierCode" label="供应商编码" width="130" />
            <el-table-column prop="supplierName" label="供应商名称" min-width="170" show-overflow-tooltip />
            <el-table-column prop="supplierType" label="类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ row.supplierType || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="supplierLevel" label="等级" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="levelTagType(row.supplierLevel)" size="small">{{ normalizeSupplierLevel(row.supplierLevel) || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="settlementMethod" label="结算方式" width="120" align="center" />
            <el-table-column label="最近供货时间" width="160" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastSupplyTime) }}</template>
            </el-table-column>
            <el-table-column prop="contactPerson" label="联系人" width="110" />
            <el-table-column prop="contactPhone" label="联系方式" width="140" />
            <el-table-column prop="purchaseAmount" label="采购金额" width="120" align="right">
              <template #default="{ row }">{{ formatCurrency(row.purchaseAmount) }}</template>
            </el-table-column>
            <el-table-column prop="address" label="地址" min-width="180" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="Number(row.status) === 1 ? 'success' : 'danger'" size="small">
                  {{ Number(row.status) === 1 ? '正常' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleView(row)" v-if="hasPermission('supplier:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="handleEdit(row)" v-if="hasPermission('supplier:edit')">
                  编辑
                </el-button>
                <el-dropdown @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="toggle" v-if="hasPermission('supplier:edit')">
                        {{ Number(row.status) === 1 ? '停用' : '启用' }}
                      </el-dropdown-item>
                      <el-dropdown-item command="delete" v-if="hasPermission('supplier:delete')" divided>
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

        <el-tab-pane label="合作分析" name="analysis" v-if="hasPermission('supplier:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>交易供应商</span>
              <strong>{{ supplierStats.dealt }}</strong>
            </div>
            <div class="summary-item">
              <span>平均采购金额</span>
              <strong>{{ formatCurrency(supplierStats.averageAmount) }}</strong>
            </div>
            <div class="summary-item">
              <span>最近有供货</span>
              <strong>{{ supplierStats.recentSupply }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">供应商采购金额排行</div>
              <div ref="amountChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">供应商等级分布</div>
              <div ref="levelChartRef" class="chart-box"></div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('supplier:view')"
      type="supplier"
      filename="供应商列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '新增供应商' : '编辑供应商'"
      width="560px"
      destroy-on-close
      @close="handleDialogClose"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" status-icon>
        <el-form-item v-if="dialogType === 'edit'" label="供应商编码" prop="supplierCode">
          <el-input v-model="form.supplierCode" disabled />
        </el-form-item>
        <el-form-item label="供应商名称" prop="supplierName">
          <el-input v-model="form.supplierName" placeholder="请输入供应商名称" clearable />
        </el-form-item>
        <el-form-item label="联系人" prop="contactPerson">
          <el-input v-model="form.contactPerson" placeholder="请输入联系人姓名" clearable />
        </el-form-item>
        <el-form-item label="联系方式" prop="contactPhone">
          <el-input v-model="form.contactPhone" placeholder="请输入联系电话" clearable />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="form.address" type="textarea" :rows="3" placeholder="请输入详细地址" />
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

    <el-dialog v-model="viewDialogVisible" title="供应商详情" width="680px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="供应商编码">{{ viewForm.supplierCode }}</el-descriptions-item>
        <el-descriptions-item label="供应商名称">{{ viewForm.supplierName }}</el-descriptions-item>
        <el-descriptions-item label="类型">{{ viewForm.supplierType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="等级">{{ normalizeSupplierLevel(viewForm.supplierLevel) || '-' }}</el-descriptions-item>
        <el-descriptions-item label="结算方式">{{ viewForm.settlementMethod || '-' }}</el-descriptions-item>
        <el-descriptions-item label="采购单数">{{ formatOrderCount(viewForm.purchaseOrderCount) }}</el-descriptions-item>
        <el-descriptions-item label="采购金额">{{ formatCurrency(viewForm.purchaseAmount) }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ viewForm.contactPerson || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系方式">{{ viewForm.contactPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ viewForm.address || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="Number(viewForm.status) === 1 ? 'success' : 'danger'" size="small">
            {{ Number(viewForm.status) === 1 ? '正常' : '停用' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="最近供货">{{ formatDateTime(viewForm.lastSupplyTime) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDateTime(viewForm.createTime) }}</el-descriptions-item>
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
import { getSupplierList, addSupplier, updateSupplier, deleteSupplier, getSupplierById } from '../../api/supplier.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const activeStatusTab = ref('all')
const advancedVisible = ref(false)
const loading = ref(false)
const supplierRows = ref([])
const searchTimer = ref(null)
const formRef = ref(null)
const amountChartRef = ref(null)
const levelChartRef = ref(null)
let amountChartInstance = null
let levelChartInstance = null

const statusMapping = {
  all: '',
  normal: 1,
  disabled: 0
}

const supplierTypeOptions = ['生产商', '品牌商', '服务商']
const supplierLevelOptions = ['A级', 'B级', 'C级']
const settlementOptions = ['月结30天', '现结', '暂停结算']

const query = reactive({
  search: '',
  supplierType: '',
  supplierLevel: '',
  settlementMethod: '',
  supplyRange: []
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
  supplierCode: '',
  supplierName: '',
  contactPerson: '',
  contactPhone: '',
  address: '',
  status: 1
})

const viewForm = reactive({
  id: 0,
  supplierCode: '',
  supplierName: '',
  contactPerson: '',
  contactPhone: '',
  address: '',
  status: 1,
  createTime: '',
  updateTime: '',
  supplierType: '',
  supplierLevel: '',
  settlementMethod: '',
  lastSupplyTime: '',
  purchaseOrderCount: 0,
  purchaseAmount: 0
})

const rules = reactive({
  supplierCode: [{ required: true, message: '请输入供应商编码', trigger: 'blur' }],
  supplierName: [{ required: true, message: '请输入供应商名称', trigger: 'blur' }],
  contactPerson: [{ required: true, message: '请输入联系人', trigger: 'blur' }],
  contactPhone: [{ required: true, message: '请输入联系方式', trigger: 'blur' }]
})

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

const pagedData = computed(() => {
  const start = (pagination.currentPage - 1) * pagination.pageSize
  return supplierRows.value.slice(start, start + pagination.pageSize)
})

const analysisTableData = computed(() => {
  return [...supplierRows.value]
    .sort((a, b) => numberValue(b.purchaseAmount) - numberValue(a.purchaseAmount))
    .slice(0, 8)
})

const supplierStats = computed(() => {
  const rows = supplierRows.value
  const amount = rows.reduce((sum, row) => sum + numberValue(row.purchaseAmount), 0)
  const dealt = rows.filter((row) => numberValue(row.purchaseAmount) > 0).length
  const recentSupply = rows.filter((row) => isRecentSupply(row.lastSupplyTime)).length

  return {
    total: rows.length,
    active: rows.filter((row) => Number(row.status) === 1).length,
    levelA: rows.filter((row) => normalizeSupplierLevel(row.supplierLevel) === 'A级').length,
    amount,
    dealt,
    recentSupply,
    averageAmount: dealt ? amount / dealt : 0
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.supplierType,
    query.supplierLevel,
    query.settlementMethod,
    query.supplyRange?.length ? 'range' : ''
  ].filter(Boolean).length
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: statusMapping[activeStatusTab.value],
    supplierType: query.supplierType,
    supplierLevel: query.supplierLevel,
    settlementMethod: query.settlementMethod
  }

  if (query.supplyRange?.length === 2) {
    params.supplyStartDate = query.supplyRange[0]
    params.supplyEndDate = query.supplyRange[1]
  }

  Object.keys(params).forEach((key) => {
    if (params[key] === '' || params[key] === undefined || params[key] === null) delete params[key]
  })

  return params
}

async function loadSuppliers() {
  loading.value = true
  try {
    const result = await getSupplierList(buildQueryParams())
    supplierRows.value = unwrap(result)
    pagination.total = supplierRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载供应商失败', error)
    supplierRows.value = []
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
  loadSuppliers()
}

function handleStatusTabChange() {
  handleImmediateSearch()
}

function handleResetFilters() {
  activeStatusTab.value = 'all'
  Object.assign(query, {
    search: '',
    supplierType: '',
    supplierLevel: '',
    settlementMethod: '',
    supplyRange: []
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
    supplierCode: '',
    supplierName: '',
    contactPerson: '',
    contactPhone: '',
    address: '',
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
    supplierCode: row.supplierCode,
    supplierName: row.supplierName,
    contactPerson: row.contactPerson,
    contactPhone: row.contactPhone,
    address: row.address,
    status: Number(row.status ?? 1)
  })
  dialogVisible.value = true
}

function handleDialogClose() {
  formRef.value?.resetFields()
}

async function handleView(row) {
  try {
    const supplier = await getSupplierById(row.id)
    Object.assign(viewForm, supplier?.data || supplier)
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取供应商详情失败')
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
    await updateSupplier({
      id: row.id,
      supplierCode: row.supplierCode,
      supplierName: row.supplierName,
      contactPerson: row.contactPerson,
      contactPhone: row.contactPhone,
      address: row.address,
      status: Number(row.status) === 1 ? 0 : 1
    })
    ElMessage.success(Number(row.status) === 1 ? '供应商已停用' : '供应商已启用')
    loadSuppliers()
  } catch {
    ElMessage.error('状态更新失败')
  }
}

function handleDelete(id) {
  ElMessageBox.confirm('确定要删除该供应商吗？删除后将被停用', '删除确认', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteSupplier(id)
      ElMessage.success('删除成功')
      loadSuppliers()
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
      const payload = { ...form }
      if (dialogType.value === 'add') {
        delete payload.supplierCode
        await addSupplier(payload)
        ElMessage.success('新增供应商成功')
      } else {
        await updateSupplier(payload)
        ElMessage.success('更新供应商成功')
      }
      dialogVisible.value = false
      loadSuppliers()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增供应商失败' : '更新供应商失败')
    } finally {
      submitLoading.value = false
    }
  })
}

function renderCharts() {
  nextTick(() => {
    renderAmountChart()
    renderLevelChart()
  })
}

function renderAmountChart() {
  if (!amountChartRef.value) return
  if (!amountChartInstance) amountChartInstance = echarts.init(amountChartRef.value)
  const rows = analysisTableData.value

  amountChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params) => {
        const items = Array.isArray(params) ? params : [params]
        const amountItem = items.find((item) => item.seriesName === '采购金额')
        const countItem = items.find((item) => item.seriesName === '采购单数')
        const name = amountItem?.axisValueLabel || countItem?.axisValueLabel || ''
        return [
          name,
          `采购金额：${formatCurrency(amountItem?.value)}`,
          `采购单数：${formatOrderCount(countItem?.value)}`
        ].join('<br/>')
      }
    },
    legend: { top: 6, right: 18, itemGap: 22 },
    grid: { left: 48, right: 64, top: 56, bottom: 42, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.supplierName || '-'),
      axisLabel: { interval: 0, rotate: rows.length > 4 ? 20 : 0 }
    },
    yAxis: [
      {
        type: 'value',
        axisLabel: { formatter: (value) => `¥${value}` },
        splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } }
      },
      {
        type: 'value',
        minInterval: 1,
        axisLabel: { formatter: (value) => `${value}单` },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '采购金额',
        type: 'bar',
        data: rows.map((item) => numberValue(item.purchaseAmount)),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '采购单数',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => numberValue(item.purchaseOrderCount)),
        symbolSize: 8,
        lineStyle: { width: 2, color: '#f59e0b' },
        itemStyle: { color: '#f59e0b' }
      }
    ]
  })
}

function renderLevelChart() {
  if (!levelChartRef.value) return
  if (!levelChartInstance) levelChartInstance = echarts.init(levelChartRef.value)
  const counts = supplierLevelOptions.map((level) => ({
    name: level,
    value: supplierRows.value.filter((item) => normalizeSupplierLevel(item.supplierLevel) === level).length
  }))

  levelChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#22c55e', '#1677ff', '#f59e0b'],
    series: [
      {
        name: '供应商等级',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        label: { formatter: '{b}: {c}' },
        data: counts
      }
    ]
  })
}

function resizeCharts() {
  amountChartInstance?.resize()
  levelChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return `¥${numberValue(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function formatOrderCount(value) {
  return `${numberValue(value)}单`
}

function normalizeSupplierLevel(level) {
  const value = String(level || '').trim().toUpperCase()
  if (value === 'A' || value === 'A级') return 'A级'
  if (value === 'B' || value === 'B级') return 'B级'
  if (value === 'C' || value === 'C级') return 'C级'
  return value
}

function levelTagType(level) {
  const normalizedLevel = normalizeSupplierLevel(level)
  if (normalizedLevel === 'A级') return 'success'
  if (normalizedLevel === 'B级') return 'primary'
  return 'warning'
}

function isRecentSupply(value) {
  if (!value) return false
  const time = new Date(String(value).replace(' ', 'T')).getTime()
  if (!Number.isFinite(time)) return false
  return Date.now() - time <= 30 * 24 * 60 * 60 * 1000
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(() => {
  loadSuppliers()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  amountChartInstance?.dispose()
  levelChartInstance?.dispose()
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
  .advanced-panel :deep(.el-date-editor) {
    width: 100%;
  }
}
</style>

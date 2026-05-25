<template>
  <div class="customer-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">
        <el-tab-pane label="客户信息列表" name="list">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">客户总数</div>
              <div class="stat-value">{{ customerStats.total }}</div>
              <div class="stat-desc">当前筛选范围</div>
            </div>
            <div class="stat-card success">
              <div class="stat-label">活跃客户</div>
              <div class="stat-value">{{ customerStats.active }}</div>
              <div class="stat-desc">近 30 天有下单</div>
            </div>
            <div class="stat-card warning">
              <div class="stat-label">高价值客户</div>
              <div class="stat-value">{{ customerStats.highValue }}</div>
              <div class="stat-desc">VIP、A级客户</div>
            </div>
            <div class="stat-card amount">
              <div class="stat-label">累计销售金额</div>
              <div class="stat-value">{{ formatCurrency(customerStats.amount) }}</div>
              <div class="stat-desc">销售订单真实金额</div>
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
                placeholder="搜索客户名称/编码/联系人/电话"
                clearable
                class="search-input"
                @keyup.enter="handleImmediateSearch"
                @input="handleSearch"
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
              <el-button @click="loadCustomers">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('customer:add')">
                <el-icon><Plus /></el-icon>
                新增客户
              </el-button>
            </div>
          </div>

          <div class="advanced-panel" v-show="advancedVisible">
            <el-select v-model="query.customerLevel" placeholder="客户等级" clearable>
              <el-option v-for="item in customerLevelOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-select v-model="query.activityStatus" placeholder="活跃度" clearable>
              <el-option v-for="item in activityOptions" :key="item" :label="item" :value="item" />
            </el-select>
            <el-date-picker
              v-model="query.orderRange"
              type="daterange"
              range-separator="至" start-placeholder="最近下单开始" end-placeholder="最近下单结束" value-format="YYYY-MM-DD"
              format="YYYY-MM-DD"
              clearable
            />
            <el-input-number v-model="query.minAmount" :min="0" :precision="2" placeholder="最低消费" controls-position="right" />
            <el-input-number v-model="query.maxAmount" :min="0" :precision="2" placeholder="最高消费" controls-position="right" />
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
            <el-table-column prop="customerCode" label="客户编码" width="130" />
            <el-table-column prop="customerName" label="客户名称" min-width="170" show-overflow-tooltip />
            <el-table-column prop="customerLevel" label="客户等级" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="levelTagType(row.customerLevel)" size="small">{{ row.customerLevel || '-' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最近下单时间" width="160" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastOrderTime) }}</template>
            </el-table-column>
            <el-table-column prop="activityStatus" label="活跃度" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="activityTagType(row.activityStatus)" size="small" effect="plain">
                  {{ row.activityStatus || '-' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="contactPerson" label="联系人" width="110" />
            <el-table-column prop="contactPhone" label="联系方式" width="140" />
            <el-table-column prop="totalSalesAmount" label="销售金额" width="120" align="right">
              <template #default="{ row }">{{ formatCurrency(row.totalSalesAmount) }}</template>
            </el-table-column>
            <el-table-column prop="orderCount" label="订单数" width="90" align="center" />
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
                <el-button link type="primary" size="small" @click="handleView(row)" v-if="hasPermission('customer:view')">
                  查看
                </el-button>
                <el-button link type="primary" size="small" @click="handleEdit(row)" v-if="hasPermission('customer:edit')">
                  编辑
                </el-button>
                <el-dropdown @command="(command) => handleMoreCommand(command, row)">
                  <el-button link type="primary" size="small">
                    更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="toggle" v-if="hasPermission('customer:edit')">
                        {{ Number(row.status) === 1 ? '停用' : '启用' }}
                      </el-dropdown-item>
                      <el-dropdown-item command="delete" v-if="hasPermission('customer:delete')" divided>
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

        <el-tab-pane label="客户价值分析" name="analysis" v-if="hasPermission('customer:view')">
          <div class="analysis-summary">
            <div class="summary-item">
              <span>平均客单价</span>
              <strong>{{ formatCurrency(customerStats.averageOrderAmount) }}</strong>
            </div>
            <div class="summary-item">
              <span>活跃度</span>
              <strong>{{ formatPercent(customerStats.activeRate) }}</strong>
            </div>
            <div class="summary-item">
              <span>未下单客户</span>
              <strong>{{ customerStats.noOrder }}</strong>
            </div>
          </div>

          <div class="analysis-grid">
            <section class="chart-panel">
              <div class="panel-title">客户销售金额排行</div>
              <div ref="valueChartRef" class="chart-box"></div>
            </section>
            <section class="chart-panel">
              <div class="panel-title">客户活跃度分析</div>
              <div ref="activityChartRef" class="chart-box"></div>
            </section>
          </div>

          <div class="activity-section">
            <section v-for="item in activityCards" :key="item.name" class="activity-card">
              <div class="activity-name">{{ item.name }}</div>
              <div class="activity-count">{{ item.count }}</div>
              <div class="activity-desc">{{ item.desc }}</div>
            </section>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('customer:view')"
      type="customer"
      filename="客户列表.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog
      v-model="dialogVisible"
      :title="dialogType === 'add' ? '新增客户' : '编辑客户'"
      width="560px"
      destroy-on-close
      @close="handleDialogClose"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" status-icon>
        <el-form-item v-if="dialogType === 'edit'" label="客户编码" prop="customerCode">
          <el-input v-model="form.customerCode" disabled />
        </el-form-item>
        <el-form-item label="客户名称" prop="customerName">
          <el-input v-model="form.customerName" placeholder="请输入企业或个人名称" clearable />
        </el-form-item>
        <el-form-item label="联系人" prop="contactPerson">
          <el-input v-model="form.contactPerson" placeholder="请输入主要对接人姓名" clearable />
        </el-form-item>
        <el-form-item label="联系方式" prop="contactPhone">
          <el-input v-model="form.contactPhone" placeholder="请输入手机或固话号码" clearable />
        </el-form-item>
        <el-form-item label="地址" prop="address">
          <el-input v-model="form.address" type="textarea" :rows="3" placeholder="请输入详细收货或办公地址" />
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

    <el-dialog v-model="viewDialogVisible" title="客户档案详情" width="700px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="客户编码">{{ viewForm.customerCode }}</el-descriptions-item>
        <el-descriptions-item label="客户名称">{{ viewForm.customerName }}</el-descriptions-item>
        <el-descriptions-item label="客户等级">{{ viewForm.customerLevel || '-' }}</el-descriptions-item>
        <el-descriptions-item label="活跃">{{ viewForm.activityStatus || '-' }}</el-descriptions-item>
        <el-descriptions-item label="销售金额">{{ formatCurrency(viewForm.totalSalesAmount) }}</el-descriptions-item>
        <el-descriptions-item label="订单数">{{ viewForm.orderCount || 0 }}</el-descriptions-item>
        <el-descriptions-item label="联系人">{{ viewForm.contactPerson || '-' }}</el-descriptions-item>
        <el-descriptions-item label="联系方式">{{ viewForm.contactPhone || '-' }}</el-descriptions-item>
        <el-descriptions-item label="地址" :span="2">{{ viewForm.address || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="Number(viewForm.status) === 1 ? 'success' : 'danger'" size="small">
            {{ Number(viewForm.status) === 1 ? '正常' : '停用' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="最近下单">{{ formatDateTime(viewForm.lastOrderTime) }}</el-descriptions-item>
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
import { getCustomerList, addCustomer, updateCustomer, deleteCustomer, getCustomerById } from '../../api/customer.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapList as unwrap } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const activeStatusTab = ref('all')
const advancedVisible = ref(false)
const loading = ref(false)
const customerRows = ref([])
const searchTimer = ref(null)
const formRef = ref(null)
const valueChartRef = ref(null)
const activityChartRef = ref(null)
let valueChartInstance = null
let activityChartInstance = null

const statusMapping = {
  all: '',
  normal: 1,
  disabled: 0
}

const customerLevelOptions = ['VIP', 'A级', 'B级', 'C级']
const activityOptions = ['活跃', '沉睡', '流失', '未下单']
const activityCardOptions = ['活跃', '沉睡', '流失']

const query = reactive({
  search: '',
  customerLevel: '',
  activityStatus: '',
  orderRange: [],
  minAmount: null,
  maxAmount: null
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
  customerCode: '',
  customerName: '',
  contactPerson: '',
  contactPhone: '',
  address: '',
  status: 1
})

const viewForm = reactive({
  id: 0,
  customerCode: '',
  customerName: '',
  contactPerson: '',
  contactPhone: '',
  address: '',
  status: 1,
  createTime: '',
  updateTime: '',
  customerLevel: '',
  activityStatus: '',
  lastOrderTime: '',
  orderCount: 0,
  totalSalesAmount: 0,
  averageOrderAmount: 0
})

const rules = reactive({
  customerName: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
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
  return customerRows.value.slice(start, start + pagination.pageSize)
})

const analysisTableData = computed(() => {
  return [...customerRows.value]
    .sort((a, b) => numberValue(b.totalSalesAmount) - numberValue(a.totalSalesAmount))
    .slice(0, 10)
})

const customerStats = computed(() => {
  const rows = customerRows.value
  const amount = rows.reduce((sum, row) => sum + numberValue(row.totalSalesAmount), 0)
  const orderCount = rows.reduce((sum, row) => sum + numberValue(row.orderCount), 0)
  const active = rows.filter((row) => row.activityStatus === '活跃').length

  return {
    total: rows.length,
    active,
    activeRate: rows.length ? active / rows.length : 0,
    highValue: rows.filter((row) => ['VIP', 'A级'].includes(row.customerLevel)).length,
    noOrder: rows.filter((row) => row.activityStatus === '未下单').length,
    amount,
    averageOrderAmount: orderCount ? amount / orderCount : 0
  }
})

const advancedFilterCount = computed(() => {
  return [
    query.customerLevel,
    query.activityStatus,
    query.orderRange?.length ? 'range' : '',
    query.minAmount !== null ? 'minAmount' : '',
    query.maxAmount !== null ? 'maxAmount' : ''
  ].filter(Boolean).length
})

const activityCards = computed(() => {
  const counts = Object.fromEntries(activityCardOptions.map((item) => [item, 0]))
  customerRows.value.forEach((row) => {
    counts[row.activityStatus] = (counts[row.activityStatus] || 0) + 1
  })

  return [
    { name: '活跃', count: counts['活跃'] || 0, desc: '近 30 天有下单' },
    { name: '沉睡', count: counts['沉睡'] || 0, desc: '31-90 天有下单' },
    { name: '流失', count: counts['流失'] || 0, desc: '超过 90 天未下单' }
  ]
})

const activityChartData = computed(() => {
  const counts = Object.fromEntries(activityOptions.map((item) => [item, 0]))
  customerRows.value.forEach((row) => {
    counts[row.activityStatus] = (counts[row.activityStatus] || 0) + 1
  })

  return activityOptions.map((name) => ({
    name,
    value: counts[name] || 0
  }))
})

function buildQueryParams() {
  const params = {
    search: query.search.trim(),
    status: statusMapping[activeStatusTab.value],
    customerLevel: query.customerLevel,
    activityStatus: query.activityStatus,
    minAmount: query.minAmount,
    maxAmount: query.maxAmount
  }

  if (query.orderRange?.length === 2) {
    params.orderStartDate = query.orderRange[0]
    params.orderEndDate = query.orderRange[1]
  }

  Object.keys(params).forEach((key) => {
    if (params[key] === '' || params[key] === undefined || params[key] === null) delete params[key]
  })

  return params
}

async function loadCustomers() {
  loading.value = true
  try {
    const result = await getCustomerList(buildQueryParams())
    customerRows.value = unwrap(result)
    pagination.total = customerRows.value.length
    if (pagination.currentPage > Math.ceil(Math.max(pagination.total, 1) / pagination.pageSize)) {
      pagination.currentPage = 1
    }
    if (activeMainTab.value === 'analysis') renderCharts()
  } catch (error) {
    console.error('加载客户失败:', error)
    customerRows.value = []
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
  loadCustomers()
}

function handleStatusTabChange() {
  handleImmediateSearch()
}

function handleResetFilters() {
  activeStatusTab.value = 'all'
  Object.assign(query, {
    search: '',
    customerLevel: '',
    activityStatus: '',
    orderRange: [],
    minAmount: null,
    maxAmount: null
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
    customerCode: '',
    customerName: '',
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
    customerCode: row.customerCode,
    customerName: row.customerName,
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
    const customer = await getCustomerById(row.id)
    Object.assign(viewForm, customer?.data || customer)
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取客户详情失败')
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
    await updateCustomer({
      id: row.id,
      customerCode: row.customerCode,
      customerName: row.customerName,
      contactPerson: row.contactPerson,
      contactPhone: row.contactPhone,
      address: row.address,
      status: Number(row.status) === 1 ? 0 : 1
    })
      ElMessage.success(Number(row.status) === 1 ? '客户已停用' : '客户已启用')
    loadCustomers()
  } catch {
    ElMessage.error('状态更新失败')
  }
}

function handleDelete(id) {
  ElMessageBox.confirm('确定要删除该客户档案吗？删除后将被停用。', '删除确认', {
    confirmButtonText: '确定删除',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteCustomer(id)
      ElMessage.success('删除成功')
      loadCustomers()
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
        delete payload.customerCode
        await addCustomer(payload)
        ElMessage.success('新增客户成功')
      } else {
        await updateCustomer(payload)
        ElMessage.success('更新客户成功')
      }
      dialogVisible.value = false
      loadCustomers()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增客户失败' : '更新客户失败')
    } finally {
      submitLoading.value = false
    }
  })
}

function renderCharts() {
  nextTick(() => {
    renderValueChart()
    renderActivityChart()
  })
}

function renderValueChart() {
  if (!valueChartRef.value) return
  if (!valueChartInstance) valueChartInstance = echarts.init(valueChartRef.value)
  const rows = analysisTableData.value

  valueChartInstance.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params) => {
        const items = Array.isArray(params) ? params : [params]
        const amountItem = items.find((item) => item.seriesName === '销售金额')
        const countItem = items.find((item) => item.seriesName === '订单数')
        const name = amountItem?.axisValueLabel || countItem?.axisValueLabel || ''
        return [
          name,
          `销售金额：${formatCurrency(amountItem?.value)}`,
          `订单数：${formatOrderCount(countItem?.value)}`
        ].join('<br/>')
      }
    },
    legend: { top: 6, right: 18, itemGap: 22 },
    grid: { left: 48, right: 64, top: 56, bottom: 42, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((item) => item.customerName || '-'),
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
        name: '销售金额',
        type: 'bar',
        data: rows.map((item) => numberValue(item.totalSalesAmount)),
        barMaxWidth: 26,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      },
      {
        name: '订单数',
        type: 'line',
        yAxisIndex: 1,
        data: rows.map((item) => numberValue(item.orderCount)),
        symbolSize: 8,
        lineStyle: { width: 2, color: '#f59e0b' },
        itemStyle: { color: '#f59e0b' }
      }
    ]
  })
}

function renderActivityChart() {
  if (!activityChartRef.value) return
  if (!activityChartInstance) activityChartInstance = echarts.init(activityChartRef.value)

  activityChartInstance.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, left: 'center' },
    color: ['#22c55e', '#f59e0b', '#ef4444', '#94a3b8'],
    series: [
      {
        name: '客户活跃',
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        label: { formatter: '{b}: {c}' },
        data: activityChartData.value
      }
    ]
  })
}

function resizeCharts() {
  valueChartInstance?.resize()
  activityChartInstance?.resize()
}

function numberValue(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function formatCurrency(value) {
  return `¥${numberValue(value).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

function formatPercent(value) {
  return `${(numberValue(value) * 100).toFixed(1)}%`
}

function formatOrderCount(value) {
  return `${numberValue(value)}单`
}

function levelTagType(level) {
  if (level === 'VIP') return 'danger'
  if (level === 'A级') return 'success'
  if (level === 'B级') return 'primary'
  return 'warning'
}

function activityTagType(status) {
  if (status === '活跃') return 'success'
  if (status === '沉睡') return 'warning'
  if (status === '流失') return 'danger'
  return 'info'
}

watch(activeMainTab, (tab) => {
  if (tab === 'analysis') renderCharts()
})

onMounted(() => {
  loadCustomers()
  window.addEventListener('resize', resizeCharts)
})

onBeforeUnmount(() => {
  clearTimeout(searchTimer.value)
  window.removeEventListener('resize', resizeCharts)
  valueChartInstance?.dispose()
  activityChartInstance?.dispose()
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

.activity-section {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 18px;
}

.activity-card {
  padding: 16px 18px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background-color: #fff;
}

.activity-name {
  color: #8a96a3;
  font-size: 14px;
}

.activity-count {
  margin-top: 8px;
  color: #102033;
  font-size: 24px;
  font-weight: 700;
}

.activity-desc {
  margin-top: 8px;
  color: #9aa5b1;
  font-size: 13px;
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
  .analysis-summary,
  .activity-section {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .analysis-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .stat-grid,
  .analysis-summary,
  .activity-section {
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

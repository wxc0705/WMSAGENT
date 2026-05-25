<template>
  <div class="inventory-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeMainTab" class="custom-tabs">

        <el-tab-pane label="实时库存台账" name="list">
          <div class="table-toolbar">
            <div class="left-tools">
              <span class="tab-title">全局库存明细</span>

              <el-select v-model="warehouseFilter" placeholder="筛选仓库" clearable style="width: 180px; margin-left: 16px;"
                @change="handleWarehouseChange">
                <el-option v-for="wh in warehouseList" :key="wh.id" :label="wh.warehouseName" :value="wh.id" />
              </el-select>

              <el-input v-model="searchText" placeholder="搜索商品/库位" class="search-input" clearable @input="handleSearch"
                style="width: 200px; margin-left: 16px;">
                <template #prefix>
                  <el-icon>
                    <Search />
                  </el-icon>
                </template>
              </el-input>
            </div>
            <div class="right-tools">
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('inventory:add')">
                <el-icon>
                  <Plus />
                </el-icon>
                手工调整库存
              </el-button>
            </div>
          </div>

          <AiInsightCard
            title="AI 库存分析"
            description="根据当前筛选条件分析库存、安全库存和锁定库存风险"
            :data="inventoryAi"
            :loading="inventoryAiLoading"
            :error="inventoryAiError"
            :cache-label="inventoryAiCacheLabel"
            table-title="库存异常"
            advice-title="优化建议"
            primary-source="risks"
            primary-subject-title="异常商品"
            @refresh="refreshInventoryAi"
            @action="handleInventoryAiAction"
            prefer-action
          />

          <el-table v-loading="loading" :data="data" :header-cell-style="tableHeaderCellStyle" style="width: 100%"
            border stripe>
            <el-table-column prop="skuCode" label="SKU" width="130">
              <template #default="scope">{{ scope.row.skuCode || '-' }}</template>
            </el-table-column>
            <el-table-column prop="productName" label="商品名称" min-width="150" show-overflow-tooltip />
            <el-table-column prop="warehouseName" label="仓库" min-width="140" show-overflow-tooltip />
            <el-table-column label="库位" min-width="140" show-overflow-tooltip>
              <template #default="scope">
                {{ scope.row.locationCode || scope.row.locationName || scope.row.locationId || '-' }}
              </template>
            </el-table-column>

            <el-table-column prop="stockNum" label="当前系统库存" width="150" align="center">
              <template #default="scope">
                <strong style="color: #1677ff; font-size: 15px;">{{ scope.row.stockNum }}</strong>
              </template>
            </el-table-column>

            <el-table-column label="最后异动时间" width="180" align="center">
              <template #default="scope">{{ formatDateTime(scope.row.updateTime) }}</template>
            </el-table-column>

            <el-table-column label="操作" width="180" fixed="right" align="center">
              <template #default="scope">
                <el-button link type="primary" size="small" @click="handleView(scope.row)"
                  v-if="hasPermission('inventory:view')">查看</el-button>
                <el-button link type="primary" size="small" @click="handleEdit(scope.row)"
                  v-if="hasPermission('inventory:edit')">编辑</el-button>
                <el-button link type="danger" size="small" @click="handleDelete(scope.row.id)"
                  v-if="hasPermission('inventory:delete')">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-container" v-if="pagination.total > 0">
            <el-pagination v-model:current-page="pagination.currentPage" v-model:page-size="pagination.pageSize"
              :page-sizes="[10, 20, 50, 100]" layout="total, sizes, prev, pager, next, jumper" :total="pagination.total"
              @size-change="handleSizeChange" @current-change="handleCurrentChange" background />
          </div>
        </el-tab-pane>

        <el-tab-pane label="库存预警监控" name="alert" v-if="hasPermission('inventory:view')">
          <div class="alert-toolbar">
            <div class="left-tools">
              <span class="tab-title">库存预警监控</span>
              <el-select v-model="alertTypeFilter" placeholder="预警类型" clearable class="alert-type-select"
                @change="loadInventoryAlerts">
                <el-option v-for="item in alertTypeOptions" :key="item.value" :label="item.label"
                  :value="item.value" />
              </el-select>
            </div>
            <el-button :loading="alertLoading" @click="loadInventoryAlerts">
              <el-icon>
                <Refresh />
              </el-icon>
              刷新预警
            </el-button>
          </div>

          <div class="alert-summary">
            <div class="alert-metric danger">
              <span>断货</span>
              <strong>{{ alertStats.outOfStock }}</strong>
            </div>
            <div class="alert-metric warning">
              <span>低库存</span>
              <strong>{{ alertStats.lowStock }}</strong>
            </div>
            <div class="alert-metric info">
              <span>锁定风险</span>
              <strong>{{ alertStats.lockedRisk }}</strong>
            </div>
            <div class="alert-metric">
              <span>待处理</span>
              <strong>{{ inventoryAlerts.length }}</strong>
            </div>
          </div>

          <el-table v-loading="alertLoading" :data="inventoryAlerts" :header-cell-style="tableHeaderCellStyle"
            style="width: 100%" border stripe empty-text="暂无库存预警">
            <el-table-column label="预警" width="130" align="center">
              <template #default="{ row }">
                <el-tag :type="alertTagType(row.alertType)" effect="light">
                  {{ alertTypeText(row.alertType) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="skuCode" label="SKU" width="130" />
            <el-table-column prop="productName" label="商品名称" min-width="160" show-overflow-tooltip />
            <el-table-column prop="warehouseName" label="范围" min-width="120" show-overflow-tooltip>
              <template #default="{ row }">
                {{ row.warehouseName || '全部仓库' }}
                <span v-if="Number(row.warehouseCount || 0) > 1" class="muted-text">
                  / {{ row.warehouseCount }} 仓
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="stockNum" label="库存" width="90" align="center" />
            <el-table-column prop="lockedNum" label="锁定" width="90" align="center" />
            <el-table-column prop="availableNum" label="可用" width="90" align="center" />
            <el-table-column prop="safeStock" label="安全库存" width="110" align="center" />
            <el-table-column label="锁定占比" width="110" align="center">
              <template #default="{ row }">{{ formatAlertRatio(row.lockedRatio) }}</template>
            </el-table-column>
            <el-table-column prop="suggestion" label="建议动作" min-width="240" show-overflow-tooltip />
            <el-table-column label="最后异动" width="170" align="center">
              <template #default="{ row }">{{ formatDateTime(row.lastUpdateTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="120" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleAlertLocate(row)">定位</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

      </el-tabs>
    </el-card>

    <ExportButton
      v-if="hasPermission('inventory:view')"
      type="inventory"
      filename="库存台账.xls"
      :get-params="buildQueryParams"
    />

    <el-dialog v-model="dialogVisible" :title="dialogType === 'add' ? '新增库存记录 (手工调账)' : '修改库存数量'" width="600px"
      destroy-on-close @close="handleDialogClose">
      <el-alert title="提示：日常库存增减应通过出入库审批流转，手工直接修改库存仅限初始化或紧急纠错。" type="warning" show-icon :closable="false"
        style="margin-bottom: 20px;" />

      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" status-icon>
        <el-form-item label="商品ID" prop="productId">
          <el-input v-model.number="form.productId" placeholder="请输入系统商品ID" :disabled="dialogType === 'edit'" />
        </el-form-item>
        <el-form-item label="仓库ID" prop="warehouseId">
          <el-input v-model.number="form.warehouseId" placeholder="请输入存储仓库ID" :disabled="dialogType === 'edit'" />
        </el-form-item>
        <el-form-item label="库位ID" prop="locationId">
          <el-input v-model.number="form.locationId" placeholder="请输入精确库位ID" :disabled="dialogType === 'edit'" />
        </el-form-item>
        <el-form-item label="库存数量" prop="stockNum">
          <el-input-number v-model="form.stockNum" :min="0" style="width: 100%;" placeholder="请输入实际在库数量" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit" :loading="submitLoading">确认提交</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialogVisible" title="库存卡片详情" width="600px" destroy-on-close>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="商品名称">{{ viewForm.productName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="SKU">{{ viewForm.skuCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="所属仓库">{{ viewForm.warehouseName || viewForm.warehouseId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="库位">{{ viewForm.locationCode || viewForm.locationName || viewForm.locationId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="当前系统库存" :span="2">
          <strong style="color: #1677ff; font-size: 16px;">{{ viewForm.stockNum }}</strong>
        </el-descriptions-item>
        <el-descriptions-item label="最后异动时间" :span="2">{{ formatDateTime(viewForm.updateTime) }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="viewDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { useTable } from '../../hooks/useTable.js'
import { getInventoryList, getInventoryAlerts, addInventory, updateInventory, deleteInventory, getInventoryById } from '../../api/inventory.js'
import { getWarehouseList } from '../../api/warehouse.js'
import { getInventoryAiAnalysis } from '../../api/agent.js'
import AiInsightCard from '../../components/AiInsightCard.vue'
import ExportButton from '../../components/ExportButton.vue'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { useAiAnalysis } from '../../hooks/useAiAnalysis.js'
import { readField } from '../../utils/fieldAlias.js'
import { unwrapList, unwrapResult } from '../../utils/apiResult.js'

const activeMainTab = ref('list')
const searchText = ref('')
const warehouseFilter = ref('')
const warehouseList = ref([])
const inventoryAlerts = ref([])
const alertLoading = ref(false)
const alertTypeFilter = ref('')
let searchTimer = null

const alertTypeOptions = [
  { label: '断货', value: 'OUT_OF_STOCK' },
  { label: '低库存', value: 'LOW_STOCK' },
  { label: '锁定风险', value: 'LOCKED_RISK' }
]
const alertTypeLabels = {
  OUT_OF_STOCK: '断货',
  LOW_STOCK: '低库存',
  LOCKED_RISK: '锁定风险'
}
const alertTagTypes = {
  OUT_OF_STOCK: 'danger',
  LOW_STOCK: 'warning',
  LOCKED_RISK: 'info'
}

const alertStats = computed(() => ({
  outOfStock: inventoryAlerts.value.filter((item) => item.alertType === 'OUT_OF_STOCK').length,
  lowStock: inventoryAlerts.value.filter((item) => item.alertType === 'LOW_STOCK').length,
  lockedRisk: inventoryAlerts.value.filter((item) => item.alertType === 'LOCKED_RISK').length
}))

const inventoryAiCacheKey = computed(() => `wms:ai:inventory:v2:${warehouseFilter.value || 'all'}:${searchText.value || ''}`)
const {
  data: inventoryAi,
  loading: inventoryAiLoading,
  error: inventoryAiError,
  cacheLabel: inventoryAiCacheLabel,
  load: loadInventoryAi,
  refresh: refreshInventoryAi
} = useAiAnalysis(
  inventoryAiCacheKey,
  () => getInventoryAiAnalysis({
    warehouseId: warehouseFilter.value,
    search: searchText.value
  }),
  'AI 库存分析失败'
)

const loadWarehouseList = async () => {
  try {
    const res = await getWarehouseList()
    warehouseList.value = unwrapList(res)
  } catch (e) {
    console.error('加载仓库列表失败', e)
  }
}

const loadInventoryAlerts = async () => {
  alertLoading.value = true
  try {
    const res = await getInventoryAlerts({
      warehouseId: warehouseFilter.value,
      search: searchText.value,
      alertType: alertTypeFilter.value,
      limit: 100
    })
    inventoryAlerts.value = unwrapList(res)
  } catch (e) {
    console.error('加载库存预警失败', e)
    ElMessage.error('加载库存预警失败')
  } finally {
    alertLoading.value = false
  }
}

const { loading, data, pagination, loadData, handleSizeChange, handleCurrentChange } = useTable(
  () => getInventoryList({ warehouseId: warehouseFilter.value, search: searchText.value })
)

const buildQueryParams = () => ({
  warehouseId: warehouseFilter.value,
  search: searchText.value
})

const reloadInventoryViews = (includeAi = false) => {
  loadData()
  loadInventoryAlerts()
  if (includeAi) {
    loadInventoryAi()
  }
}

const handleSearch = () => {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    pagination.currentPage = 1
    reloadInventoryViews(true)
  }, 300)
}

const handleWarehouseChange = () => {
  pagination.currentPage = 1
  reloadInventoryViews(true)
}

const handleInventoryAiAction = async (row, actionType = 'view') => {
  const keyword = inventoryAiKeyword(row)
  const inventoryId = inventoryAiRecordId(row)
  activeMainTab.value = 'list'
  if (keyword) {
    searchText.value = keyword
  }
  pagination.currentPage = 1
  loadData()

  if (actionType === 'view' && inventoryId) {
    try {
      const inventory = await getInventoryById(inventoryId)
      Object.assign(viewForm, unwrapResult(inventory, {}))
      viewDialogVisible.value = true
      ElMessage.success(keyword ? `已打开异常库存：${keyword}` : '已打开异常库存详情')
    } catch {
      ElMessage.error('获取库存详情失败')
    }
    return
  }

  if (actionType === 'handle') {
    ElMessage.warning(keyword
      ? `已定位异常商品：${keyword}。请复核库存后安排补货、调拨或手工调整。`
      : '已回到库存台账，请复核异常库存后安排补货、调拨或手工调整。')
    return
  }

  ElMessage.success(keyword
    ? `已筛选异常商品：${keyword}`
    : '已回到库存台账，请查看异常库存记录。')
}

const inventoryAiKeyword = (row = {}) => {
  const source = row?.source || row || {}
  return readField(source, ['productName', 'product_name', 'skuCode', 'sku_code'], '')
    || subjectKeyword(source.subject || row?.subject)
}

const inventoryAiRecordId = (row = {}) => {
  const source = row?.source || row || {}
  return readField(source, ['inventoryId', 'inventory_id'], null)
}

const subjectKeyword = (subject = '') => {
  const [name] = String(subject).split('/')
  return name?.trim() || ''
}

const handleAlertLocate = (row = {}) => {
  activeMainTab.value = 'list'
  searchText.value = row.skuCode || row.productName || ''
  pagination.currentPage = 1
  loadData()
  ElMessage.success(row.productName ? `已定位预警商品：${row.productName}` : '已定位预警商品')
}

const alertTypeText = (type) => {
  return alertTypeLabels[type] || '库存预警'
}

const alertTagType = (type) => {
  return alertTagTypes[type] || 'info'
}

const formatAlertRatio = (value) => {
  const ratio = Number(value || 0)
  return `${Math.round(ratio * 100)}%`
}

const tableHeaderCellStyle = () => ({
  color: '#4f5d6b',
  backgroundColor: '#f5f7fa',
  fontWeight: 600
})

// --- 弹窗与表单状态 ---
const dialogVisible = ref(false)
const viewDialogVisible = ref(false)
const dialogType = ref('add')
const submitLoading = ref(false)
const formRef = ref(null)

const form = reactive({
  id: 0,
  productId: '',
  warehouseId: '',
  locationId: '',
  stockNum: 0,
  updateTime: ''
})

const viewForm = reactive({
  id: 0,
  productId: 0,
  skuCode: '',
  productName: '',
  warehouseId: 0,
  warehouseName: '',
  locationId: 0,
  locationCode: '',
  locationName: '',
  stockNum: 0,
  updateTime: ''
})

const rules = reactive({
  productId: [
    { required: true, message: '请输入商品ID', trigger: 'blur' }
  ],
  warehouseId: [
    { required: true, message: '请输入仓库ID', trigger: 'blur' }
  ],
  stockNum: [
    { required: true, message: '请输入库存数量', trigger: 'blur' }
  ]
})

// --- 业务交互 ---
const resetForm = () => {
  Object.assign(form, {
    id: 0,
    productId: '',
    warehouseId: '',
    locationId: '',
    stockNum: 0,
    updateTime: ''
  })
}

const handleAdd = () => {
  dialogType.value = 'add'
  resetForm()
  dialogVisible.value = true
}

const handleEdit = (row) => {
  dialogType.value = 'edit'
  Object.assign(form, {
    id: row.id,
    productId: row.productId,
    warehouseId: row.warehouseId,
    locationId: row.locationId,
    stockNum: row.stockNum,
    updateTime: row.updateTime
  })
  dialogVisible.value = true
}

const handleView = async (row) => {
  try {
    const inventory = await getInventoryById(row.id)
    Object.assign(viewForm, unwrapResult(inventory, {}))
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取库存详情失败')
  }
}

const handleDelete = (id) => {
  ElMessageBox.confirm('危险操作：确定要直接删除此库存记录吗？这可能导致台账不平！', '高危预警', {
    confirmButtonText: '强制删除',
    cancelButtonText: '取消',
    type: 'error'
  }).then(async () => {
    try {
      await deleteInventory(id)
      ElMessage.success('删除成功')
      reloadInventoryViews()
    } catch {
      ElMessage.error('删除失败')
    }
  }).catch(() => { })
}

const handleDialogClose = () => {
  formRef.value?.resetFields()
}

const handleSubmit = async () => {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogType.value === 'add') {
        await addInventory({ ...form })
        ElMessage.success('手工添加库存成功')
      } else {
        await updateInventory({ ...form })
        ElMessage.success('库存修改成功')
      }
      dialogVisible.value = false
      reloadInventoryViews()
    } catch {
      ElMessage.error(dialogType.value === 'add' ? '新增失败' : '修改失败')
    } finally {
      submitLoading.value = false
    }
  })
}

onMounted(() => {
  loadWarehouseList()
  reloadInventoryViews(true)
})
</script>

<style scoped>
/* 页面基础布局 */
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

/* 工具栏 */
.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  padding-bottom: 16px;
}

.alert-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  padding-bottom: 16px;
}

.left-tools {
  display: flex;
  align-items: center;
  min-width: 0;
}

.alert-type-select {
  width: 150px;
  margin-left: 16px;
}

.tab-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.alert-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.alert-metric {
  min-height: 74px;
  padding: 14px 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.alert-metric span {
  color: #64748b;
  font-size: 13px;
}

.alert-metric strong {
  margin-top: 6px;
  color: #1f2937;
  font-size: 24px;
  line-height: 1;
}

.alert-metric.danger {
  border-color: #f4b3b3;
  background: #fff7f7;
}

.alert-metric.warning {
  border-color: #f6d58d;
  background: #fffaf0;
}

.alert-metric.info {
  border-color: #b9d7ff;
  background: #f4f8ff;
}

.muted-text {
  color: #8c939d;
  font-size: 12px;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

/* 深度修改 Element Plus Tabs 以匹配品牌蓝 */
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

/* 紧凑按钮 */
:deep(.el-table .el-button--small) {
  padding: 4px 8px;
}

@media (max-width: 960px) {
  .alert-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .alert-toolbar {
    align-items: stretch;
    flex-direction: column;
    gap: 12px;
  }
}
</style>

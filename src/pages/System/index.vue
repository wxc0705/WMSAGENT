<template>
  <div class="system-page page-container">
    <el-card shadow="never" class="content-card">
      <el-tabs v-model="activeTab" class="custom-tabs">

        <el-tab-pane label="参数配置" name="params">
          <div class="table-toolbar">
            <div class="left-tools">
              <span class="tab-title">系统参数列表</span>
            </div>
            <div class="right-tools">
              <el-button type="primary" @click="handleAdd" v-if="hasPermission('system:add')">
                <el-icon>
                  <Plus />
                </el-icon>
                新增系统设置
              </el-button>
            </div>
          </div>

          <el-table v-loading="loading" :data="data" style="width: 100%" border stripe>
            <el-table-column prop="id" label="ID" width="80" align="center" />
            <el-table-column prop="settingKey" label="设置键" />
            <el-table-column label="设置值">
              <template #default="scope">{{ formatSettingValue(scope.row) }}</template>
            </el-table-column>
            <el-table-column prop="description" label="描述" show-overflow-tooltip />
            <el-table-column prop="updateUser" label="更新人ID" width="100" align="center" />
            <el-table-column label="更新时间" width="180" align="center">
              <template #default="scope">{{ formatDateTime(scope.row.updateTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="200" fixed="right" align="center">
              <template #default="scope">
                <el-button link type="primary" size="small" @click="handleView(scope.row)"
                  v-if="hasPermission('system:view')">查看</el-button>
                <el-button link type="primary" size="small" @click="handleEdit(scope.row)"
                  v-if="hasPermission('system:edit')">编辑</el-button>
                <el-button link type="danger" size="small" @click="handleDelete(scope.row.id)"
                  v-if="hasPermission('system:delete')">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-container">
            <el-pagination v-model:current-page="pagination.currentPage" v-model:page-size="pagination.pageSize"
              :page-sizes="[10, 20, 50, 100]" layout="total, sizes, prev, pager, next, jumper" :total="pagination.total"
              @size-change="handleSizeChange" @current-change="handleCurrentChange" background />
          </div>
        </el-tab-pane>

        <el-tab-pane label="运行环境" name="environment" v-if="hasPermission('system:view')">
          <div class="info-container">
            <el-descriptions title="服务器状态" :column="2" border>
              <el-descriptions-item label="系统架构">x86_64</el-descriptions-item>
              <el-descriptions-item label="操作系统">Linux</el-descriptions-item>
              <el-descriptions-item label="Node版本">v18.17.0</el-descriptions-item>
              <el-descriptions-item label="当前环境">Production</el-descriptions-item>
            </el-descriptions>
          </div>
        </el-tab-pane>

      </el-tabs>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogType === 'add' ? '新增系统设置' : '编辑系统设置'" width="520px"
      destroy-on-close>
      <el-form :model="form" label-width="100px" status-icon>
        <el-form-item label="设置键" required>
          <el-input v-model="form.settingKey" placeholder="请输入设置键 (如: sys_theme)" />
        </el-form-item>
        <el-form-item label="设置值" required>
          <el-select v-if="settingValueOptions.length" v-model="form.settingValue" placeholder="请选择设置值" style="width: 100%">
            <el-option
              v-for="option in settingValueOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-input v-else v-model="form.settingValue" placeholder="请输入设置值" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入参数描述" />
        </el-form-item>
        <el-form-item label="更新人ID">
          <el-input v-model.number="form.updateUser" disabled />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmit">确定</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialogVisible" title="系统设置详情" width="520px">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="设置键">{{ viewForm.settingKey }}</el-descriptions-item>
        <el-descriptions-item label="设置值">{{ formatSettingValue(viewForm) }}</el-descriptions-item>
        <el-descriptions-item label="描述">{{ viewForm.description }}</el-descriptions-item>
        <el-descriptions-item label="更新人ID">{{ viewForm.updateUser }}</el-descriptions-item>
        <el-descriptions-item label="更新时间">{{ formatDateTime(viewForm.updateTime) }}</el-descriptions-item>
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
import { Plus } from '@element-plus/icons-vue'
import { useTable } from '../../hooks/useTable.js'
import { getSystemSettings, addSystemSetting, updateSystemSetting, deleteSystemSetting, getSystemSettingById } from '../../api/system.js'
import { hasPermission } from '../../utils/permission.js'
import { formatDateTime } from '../../utils/date.js'
import { unwrapResult } from '../../utils/apiResult.js'

// --- 新增：Tab 激活状态控制 ---
const activeTab = ref('params')

const { loading, data, pagination, loadData, handleSizeChange, handleCurrentChange } = useTable(() => getSystemSettings())

const dialogVisible = ref(false)
const viewDialogVisible = ref(false)
const dialogType = ref('add')

const form = reactive({
  id: 0,
  settingKey: '',
  settingValue: '',
  description: '',
  updateUser: 0,
  updateTime: ''
})

const viewForm = reactive({
  id: 0,
  settingKey: '',
  settingValue: '',
  description: '',
  updateUser: 0,
  updateTime: ''
})

const settingValueOptionMap = {
  WMS_ALLOW_MIXED_LOCATION: [
    { label: '禁用', value: '0' },
    { label: '启用', value: '1' }
  ]
}

const settingValueOptions = computed(() => settingValueOptionMap[form.settingKey] || [])

const formatSettingValue = (row) => {
  const options = settingValueOptionMap[row?.settingKey] || []
  const option = options.find((item) => item.value === String(row?.settingValue ?? ''))
  return option ? option.label : (row?.settingValue ?? '-')
}

const resetForm = () => {
  Object.assign(form, {
    id: 0,
    settingKey: '',
    settingValue: '',
    description: '',
    updateUser: Number(localStorage.getItem('userId') || 0),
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
  Object.assign(form, row)
  dialogVisible.value = true
}

const handleView = async (row) => {
  try {
    const setting = await getSystemSettingById(row.id)
    Object.assign(viewForm, unwrapResult(setting, {}))
    viewDialogVisible.value = true
  } catch {
    ElMessage.error('获取系统设置详情失败')
  }
}

const handleDelete = (id) => {
  ElMessageBox.confirm('确定要删除这个系统设置吗？此操作不可逆！', '删除确认', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    try {
      await deleteSystemSetting(id)
      ElMessage.success('删除成功')
      loadData()
    } catch {
      ElMessage.error('删除失败')
    }
  }).catch(() => { })
}

const handleSubmit = async () => {
  try {
    const payload = {
      ...form,
      update_user: form.updateUser || Number(localStorage.getItem('userId') || 0)
    }
    if (dialogType.value === 'add') {
      await addSystemSetting(payload)
      ElMessage.success('新增成功')
    } else {
      await updateSystemSetting(payload)
      ElMessage.success('更新成功')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    ElMessage.error(dialogType.value === 'add' ? '新增失败' : '更新失败')
  }
}

onMounted(() => {
  resetForm()
  loadData()
})
</script>

<style scoped>
/* 页面基础容器 */
.page-container {
  padding: 20px;
  background-color: #f0f2f5;
  /* 配合 App.vue 的侧边栏背景 */
  min-height: calc(100vh - 60px);
}

/* 内容卡片重置 */
.content-card {
  border-radius: 8px;
  border: none;
  min-height: 500px;
}

/* 工具栏布局 */
.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  padding-bottom: 16px;
}

.tab-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

/* 分页器对齐 */
.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

/* 其他信息容器 */
.info-container {
  padding: 10px 0;
}

/* 深度修改 Element Plus Tabs 样式以适配主题蓝 */
:deep(.el-tabs__item.is-active) {
  color: #1677ff;
  font-weight: bold;
}

:deep(.el-tabs__active-bar) {
  background-color: #1677ff;
}

:deep(.el-tabs__item:hover) {
  color: #4096ff;
}

/* 优化表格操作按钮为 link 样式，使视觉更清爽 */
:deep(.el-table .el-button--small) {
  padding: 4px 8px;
}
</style>

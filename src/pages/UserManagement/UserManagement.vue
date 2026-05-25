<template>
  <div class="user-management-container page-container">
    <el-row :gutter="16" class="stats-overview">
      <el-col :span="6" v-for="item in statsData" :key="item.title">
        <el-card shadow="never" class="stat-card">
          <div class="stat-content">
            <div class="stat-info">
              <span class="stat-title">{{ item.title }}</span>
              <span class="stat-value">{{ item.value }}</span>
            </div>
            <el-icon class="stat-icon" :style="{ color: item.color }">
              <component :is="item.icon" />
            </el-icon>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="table-wrapper-card">
      <CommonTable :loading="loading" :data="tableDataList" :pagination="pagination" searchPlaceholder="搜索账号、姓名或角色"
        @search="handleSearch" @sizeChange="handleSizeChange" @currentChange="handleCurrentChange">
        <template #left-actions>
          <el-select v-model="roleFilter" placeholder="按角色筛选" clearable @change="handleRoleFilter" style="width: 180px">
            <el-option label="系统管理员" value="Administrator" />
            <el-option label="仓库专员" value="Warehouse Staff" />
            <el-option label="采购专员" value="Purchasing Staff" />
            <el-option label="销售专员" value="Sales Staff" />
          </el-select>
        </template>

        <template #actions>
          <el-button type="primary" @click="handleAdd">
            <el-icon>
              <Plus />
            </el-icon> 新增系统用户
          </el-button>
        </template>

        <el-table-column label="用户信息" min-width="220">
          <template #default="scope">
            <div class="user-info-cell">
              <el-avatar :size="32" :src="avatarUrl(scope.row.username)" />
              <div class="user-detail">
                <span class="real-name">{{ scope.row.realName || scope.row.username }}</span>
                <span class="username">@{{ scope.row.username }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="系统角色" width="170">
          <template #default="scope">
            <el-tag :type="getRoleTagType(scope.row.role)" effect="plain" round>
              {{ getRoleLabel(scope.row.role) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="账号状态" width="120" align="center">
          <template #default="scope">
            <el-switch :model-value="scope.row.status" :active-value="1" :inactive-value="0"
              :disabled="isAdministrator(scope.row)" @change="(val) => handleStatusChange(scope.row, val)" />
          </template>
        </el-table-column>

        <el-table-column prop="createTime" label="注册时间" width="190" sortable>
          <template #default="scope">{{ formatDateTime(scope.row.createTime) }}</template>
        </el-table-column>

        <el-table-column label="操作" width="150" fixed="right" align="right">
          <template #default="scope">
            <el-button link type="primary" @click="handleEdit(scope.row)">编辑</el-button>
            <el-divider direction="vertical" />
            <el-button link type="danger" :disabled="isAdministrator(scope.row) || scope.row.status === 0"
              @click="handleDisable(scope.row)">
              禁用
            </el-button>
          </template>
        </el-table-column>
      </CommonTable>
    </el-card>

    <BaseDialog v-model:visible="dialogVisible" :title="dialogType === 'add' ? '创建新账户' : '修改账户权限'" width="520px"
      :loading="submitLoading" @submit="handleSubmit">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="登录账号" prop="username">
              <el-input v-model="form.username" placeholder="唯一工号/拼音" :disabled="dialogType === 'edit'" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="真实姓名" prop="realName">
              <el-input v-model="form.realName" placeholder="员工姓名" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="初始密码" prop="password" v-if="dialogType === 'add'">
          <el-input v-model="form.password" type="password" show-password placeholder="设置初始登录密码" />
        </el-form-item>
        <el-form-item label="分配职能角色" prop="role">
          <el-select v-model="form.role" placeholder="选择岗位角色" style="width: 100%">
            <el-option label="系统管理员" value="Administrator" />
            <el-option label="仓库专员" value="Warehouse Staff" />
            <el-option label="采购专员" value="Purchasing Staff" />
            <el-option label="销售专员" value="Sales Staff" />
          </el-select>
        </el-form-item>
      </el-form>
    </BaseDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { CircleCheck, Operation, Plus, User, Warning } from '@element-plus/icons-vue'
import { addUser, getUserList, updateUser, updateUserStatus } from '../../api/user.js'
import { formatDateTime } from '../../utils/date.js'
import { useTable } from '../../hooks/useTable.js'
import { unwrapList } from '../../utils/apiResult.js'
import CommonTable from '../../components/CommonTable.vue'
import BaseDialog from '../../components/BaseDialog.vue'

const roleFilter = ref('')
const keyword = ref('')
const dialogVisible = ref(false)
const dialogType = ref('add')
const submitLoading = ref(false)
const formRef = ref(null)
const allUsers = ref([])

const fetchUsers = async (query) => {
  const res = await getUserList()
  const users = unwrapList(res)
  allUsers.value = users

  const text = (query.keyword || '').trim().toLowerCase()
  const role = query.role || ''
  const filtered = users.filter((item) => {
    const matchedText = !text
      || String(item.username || '').toLowerCase().includes(text)
      || String(item.realName || '').toLowerCase().includes(text)
      || getRoleLabel(item.role).toLowerCase().includes(text)
    const matchedRole = !role || normalizeRole(item.role) === role
    return matchedText && matchedRole
  })

  const start = (query.page - 1) * query.pageSize
  return {
    data: filtered.slice(start, start + query.pageSize),
    total: filtered.length
  }
}

const { loading, data, pagination, loadData, handleSizeChange, handleCurrentChange } = useTable(fetchUsers)

const tableDataList = computed(() => Array.isArray(data.value) ? data.value : [])

const statsData = computed(() => {
  const activeCount = allUsers.value.filter((item) => item.status === 1).length
  const roles = new Set(allUsers.value.map((item) => normalizeRole(item.role)).filter(Boolean))
  return [
    { title: '账号总数', value: allUsers.value.length, icon: User, color: '#1677ff' },
    { title: '活跃账户', value: activeCount, icon: CircleCheck, color: '#52c41a' },
    { title: '角色类型', value: roles.size, icon: Operation, color: '#722ed1' },
    { title: '待处理申诉', value: 0, icon: Warning, color: '#faad14' }
  ]
})

const roleMap = {
  ADMIN: 'Administrator',
  Administrator: 'Administrator',
  WORKER: 'Warehouse Staff',
  'Warehouse Staff': 'Warehouse Staff',
  PURCHASING: 'Purchasing Staff',
  'Purchasing Staff': 'Purchasing Staff',
  SALES: 'Sales Staff',
  'Sales Staff': 'Sales Staff'
}

const roleLabelMap = {
  Administrator: '系统管理员',
  'Warehouse Staff': '仓库专员',
  'Purchasing Staff': '采购专员',
  'Sales Staff': '销售专员'
}

const form = reactive({ id: 0, username: '', realName: '', password: '', role: 'Warehouse Staff', status: 1 })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入初始密码', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }]
}

const normalizeRole = (role) => roleMap[role] || role
const getRoleLabel = (role) => roleLabelMap[normalizeRole(role)] || role || '-'
const isAdministrator = (row) => normalizeRole(row.role) === 'Administrator'

const getRoleTagType = (role) => {
  const map = {
    Administrator: 'danger',
    'Warehouse Staff': 'warning',
    'Purchasing Staff': 'success',
    'Sales Staff': 'primary'
  }
  return map[normalizeRole(role)] || 'info'
}

const avatarUrl = (username) => `https://api.dicebear.com/7.x/avataaars/svg?seed=${encodeURIComponent(username || 'user')}`

const reloadUsers = () => loadData({ keyword: keyword.value, role: roleFilter.value })

const handleSearch = (value) => {
  keyword.value = value
  pagination.currentPage = 1
  reloadUsers()
}

const handleRoleFilter = (value) => {
  roleFilter.value = value
  pagination.currentPage = 1
  reloadUsers()
}

const handleStatusChange = async (row, value) => {
  try {
    await updateUserStatus(row.id, value)
    ElMessage.success(`${row.realName || row.username} 已${value ? '启用' : '禁用'}`)
    await reloadUsers()
  } catch (error) {
    await reloadUsers()
  }
}

const handleAdd = () => {
  dialogType.value = 'add'
  Object.assign(form, { id: 0, username: '', realName: '', password: '', role: 'Warehouse Staff', status: 1 })
  dialogVisible.value = true
}

const handleEdit = (row) => {
  dialogType.value = 'edit'
  Object.assign(form, {
    id: row.id,
    username: row.username,
    realName: row.realName,
    password: '',
    role: normalizeRole(row.role),
    status: row.status
  })
  dialogVisible.value = true
}

const handleDisable = (row) => {
  ElMessageBox.confirm(`确定禁用账号 ${row.username} 吗？`, '禁用账号', { type: 'warning' }).then(async () => {
    await updateUserStatus(row.id, 0)
    ElMessage.success('账号已禁用')
    await reloadUsers()
  })
}

const handleSubmit = async () => {
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (dialogType.value === 'add') {
        await addUser({
          username: form.username,
          realName: form.realName,
          password: form.password,
          role: form.role
        })
      } else {
        await updateUser({
          id: form.id,
          realName: form.realName,
          role: form.role,
          status: form.status
        })
      }
      ElMessage.success('操作执行成功')
      dialogVisible.value = false
      await reloadUsers()
    } finally {
      submitLoading.value = false
    }
  })
}

onMounted(() => reloadUsers())
</script>

<style scoped>
.user-management-container {
  padding: 16px 20px;
}

.stats-overview {
  margin-bottom: 20px;
}

.stat-card {
  border: none;
  border-radius: 8px;
  transition: transform 0.2s ease;
}

.stat-card:hover {
  transform: translateY(-2px);
}

.stat-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.stat-info {
  display: flex;
  flex-direction: column;
}

.stat-title {
  font-size: 13px;
  color: #8c8c8c;
  margin-bottom: 4px;
}

.stat-value {
  font-size: 22px;
  font-weight: 700;
  color: #262626;
}

.stat-icon {
  font-size: 28px;
  opacity: 0.8;
}

.table-wrapper-card {
  border: none;
  border-radius: 8px;
  min-height: calc(100vh - 240px);
}

.user-info-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-detail {
  display: flex;
  flex-direction: column;
}

.real-name {
  font-weight: 600;
  color: #262626;
  font-size: 14px;
}

.username {
  font-size: 12px;
  color: #8c8c8c;
}

:deep(.el-table__header) {
  background-color: #fafafa;
}

:deep(.el-form--label-top .el-form-item__label) {
  font-weight: 600;
  padding-bottom: 4px;
}
</style>

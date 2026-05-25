<template>
  <div class="login-container">
    <div class="login-box">
      <div class="login-left">
        <div class="brand-info">
          <div class="logo-placeholder">
            <el-icon :size="48" color="#fff">
              <Box />
            </el-icon>
          </div>
          <h1>智能仓库管理系统</h1>
          <p>Enterprise Warehouse Management System</p>
          <ul class="feature-list">
            <li><el-icon><Select /></el-icon> 多角色精细化权限管控</li>
            <li><el-icon><Select /></el-icon> 实时库存与单据流转</li>
            <li><el-icon><Select /></el-icon> 全链路可视化数据报表</li>
          </ul>
        </div>
      </div>

      <div class="login-right">
        <div class="login-form-wrapper">
          <div class="form-header">
            <h2>欢迎登录</h2>
            <p>请选择您的专属角色入口进行身份验证</p>
          </div>

          <el-tabs v-model="loginForm.role" class="role-tabs" @tab-change="handleRoleChange">
            <el-tab-pane label="系统管理员" name="Administrator" />
            <el-tab-pane label="仓库专员" name="Warehouse Staff" />
            <el-tab-pane label="采购专员" name="Purchasing Staff" />
            <el-tab-pane label="销售专员" name="Sales Staff" />
          </el-tabs>

          <el-form :model="loginForm" :rules="rules" ref="loginFormRef" size="large" class="login-form">
            <el-form-item prop="username">
              <el-input v-model="loginForm.username" placeholder="请输入用户名" clearable @keyup.enter="handleLogin">
                <template #prefix>
                  <el-icon>
                    <User />
                  </el-icon>
                </template>
              </el-input>
            </el-form-item>

            <el-form-item prop="password">
              <el-input v-model="loginForm.password" type="password" placeholder="请输入密码" show-password
                @keyup.enter="handleLogin">
                <template #prefix>
                  <el-icon>
                    <Lock />
                  </el-icon>
                </template>
              </el-input>
            </el-form-item>

            <el-form-item>
              <el-button type="primary" @click="handleLogin" :loading="loading" class="login-btn">
                {{ loading ? '身份验证中...' : '登 录 系统' }}
              </el-button>
            </el-form-item>
          </el-form>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Box, Select } from '@element-plus/icons-vue'
import { login } from '../../api/user.js'

const router = useRouter()
const loginFormRef = ref(null)

const loginForm = reactive({
  username: '',
  password: '',
  role: 'Administrator' // 默认管理员入口
})

const loading = ref(false)

// 表单前端基础校验规则
const rules = reactive({
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 32, message: '用户名长度应为 3-32 位', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度应为 6-64 位', trigger: 'blur' }
  ]
})

// 切换角色入口时清空表单（可选逻辑，提升安全性）
const handleRoleChange = () => {
  loginForm.username = ''
  loginForm.password = ''
  if (loginFormRef.value) {
    loginFormRef.value.clearValidate()
  }
}

const handleLogin = async () => {
  if (!loginFormRef.value) return

  // 触发 Element Plus 内置表单校验
  await loginFormRef.value.validate(async (valid) => {
    if (!valid) return

    loading.value = true

    try {
      // 调用后端登录API
      const response = await login({
        username: loginForm.username.trim(),
        password: loginForm.password.trim(),
        role: loginForm.role
      })

      const result = response
      if (!result || result.code !== 200 || !result.data?.token) {
        throw new Error(result?.message || '登录响应异常')
      }

      // 存储登录信息
      localStorage.setItem('token', result.data.token)
      localStorage.setItem('username', result.data.username || loginForm.username)
      localStorage.setItem('roles', result.data.role || loginForm.role)
      if (result.data.userId) {
        localStorage.setItem('userId', String(result.data.userId))
      }

      ElMessage.success(`欢迎回来，${loginForm.role}！`)
      router.push('/') // 登录成功后跳转到首页
    } catch (error) {
      ElMessage.error(error?.message || '登录失败，请检查用户名或权限匹配情况')
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
/* 全局背景 */
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100vh;
  background: linear-gradient(135deg, #f0f2f5 0%, #e6f7ff 100%);
}

/* 登录面板主容器 */
.login-box {
  display: flex;
  width: 900px;
  height: 520px;
  background-color: #fff;
  border-radius: 12px;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.08);
  overflow: hidden;
}

/* 左侧品牌区 */
.login-left {
  flex: 1;
  background: linear-gradient(135deg, #1677ff 0%, #0958d9 100%);
  color: #fff;
  padding: 50px 40px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  position: relative;
  overflow: hidden;
}

/* 左侧装饰背景（可选） */
.login-left::after {
  content: '';
  position: absolute;
  top: -50%;
  right: -50%;
  width: 100%;
  height: 200%;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.1) 0%, transparent 60%);
  transform: rotate(30deg);
}

.brand-info {
  position: relative;
  z-index: 1;
}

.logo-placeholder {
  margin-bottom: 24px;
}

.brand-info h1 {
  font-size: 28px;
  margin: 0 0 10px 0;
  font-weight: bold;
  letter-spacing: 2px;
}

.brand-info p {
  font-size: 14px;
  opacity: 0.8;
  margin: 0 0 40px 0;
}

.feature-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.feature-list li {
  display: flex;
  align-items: center;
  font-size: 15px;
  margin-bottom: 16px;
  opacity: 0.9;
}

.feature-list li .el-icon {
  margin-right: 10px;
  font-size: 18px;
}

/* 右侧表单区 */
.login-right {
  flex: 1.2;
  padding: 50px 60px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.form-header {
  margin-bottom: 30px;
}

.form-header h2 {
  margin: 0 0 8px 0;
  font-size: 24px;
  color: #333;
}

.form-header p {
  margin: 0;
  font-size: 14px;
  color: #888;
}

/* 覆盖 Element Plus Tabs 样式以适应登录页 */
.role-tabs {
  margin-bottom: 24px;
}

:deep(.role-tabs .el-tabs__item) {
  font-size: 15px;
  color: #666;
}

:deep(.role-tabs .el-tabs__item.is-active) {
  color: #1677ff;
  font-weight: bold;
}

:deep(.role-tabs .el-tabs__active-bar) {
  background-color: #1677ff;
}

.login-form {
  margin-top: 10px;
}

.login-btn {
  width: 100%;
  height: 44px;
  font-size: 16px;
  letter-spacing: 4px;
  margin-top: 10px;
  border-radius: 6px;
  background-color: #1677ff;
  border-color: #1677ff;
}

.login-btn:hover {
  background-color: #4096ff;
  border-color: #4096ff;
}
</style>

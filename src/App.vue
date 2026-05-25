<template>
  <div id="app">
    <el-container v-if="isLoggedIn" class="layout" :class="{ 'sidebar-collapsed': isCollapse }">
      <el-aside :width="asideWidth" class="aside"
        :class="{ 'is-collapsed': isCollapse, 'is-animating': isAsideAnimating }">
        <div class="brand">
          <el-icon class="brand-icon">
            <Box />
          </el-icon>
          <span class="brand-title">WMS 仓储管理</span>
        </div>
        <el-menu :default-active="activeMenu" router :collapse="isCollapse" :collapse-transition="false"
          class="side-menu">
          <el-menu-item index="/dashboard" v-if="hasPermission('dashboard')"><el-icon>
              <DataAnalysis />
            </el-icon><template #title>AI 仪表盘</template></el-menu-item>
          <el-menu-item index="/chatAI" v-if="hasPermission('chatAI')"><el-icon>
              <ChatDotRound />
            </el-icon><template #title>AI 助手</template></el-menu-item>
          <el-menu-item index="/agentTrace" v-if="hasPermission('agentTrace')"><el-icon>
              <DataAnalysis />
            </el-icon><template #title>Agent Trace</template></el-menu-item>
          <el-menu-item index="/supplier" v-if="hasPermission('supplier')"><el-icon>
              <UserFilled />
            </el-icon><template #title>供应商管理</template></el-menu-item>
          <el-menu-item index="/customer" v-if="hasPermission('customer')"><el-icon>
              <User />
            </el-icon><template #title>客户管理</template></el-menu-item>
          <el-menu-item index="/warehouse" v-if="hasPermission('warehouse')"><el-icon>
              <OfficeBuilding />
            </el-icon><template #title>仓库管理</template></el-menu-item>
          <el-menu-item index="/location" v-if="hasPermission('location')"><el-icon>
              <Location />
            </el-icon><template #title>库位管理</template></el-menu-item>
          <el-menu-item index="/product" v-if="hasPermission('product')"><el-icon>
              <Box />
            </el-icon><template #title>商品管理</template></el-menu-item>
          <el-menu-item index="/purchase" v-if="hasPermission('purchase')"><el-icon>
              <ShoppingCart />
            </el-icon><template #title>采购AI管理</template></el-menu-item>
          <el-menu-item index="/sales" v-if="hasPermission('sales')"><el-icon>
              <Money />
            </el-icon><template #title>销售AI管理</template></el-menu-item>
          <el-menu-item index="/stockInApproval" v-if="hasPermission('stockInApproval')"><el-icon>
              <Download />
            </el-icon><template #title>入库单处理</template></el-menu-item>
          <el-menu-item index="/stockOutApproval" v-if="hasPermission('stockOutApproval')"><el-icon>
              <Upload />
            </el-icon><template #title>出库单处理</template></el-menu-item>
          <el-menu-item index="/inventoryTransfer" v-if="hasPermission('inventoryTransfer')"><el-icon>
              <Refresh />
            </el-icon><template #title>库存调拨</template></el-menu-item>
          <el-menu-item index="/inventory" v-if="hasPermission('inventory')"><el-icon>
              <Tickets />
            </el-icon><template #title>库存AI台账</template></el-menu-item>
          <el-menu-item index="/inventoryCheck" v-if="hasPermission('inventoryCheck')"><el-icon>
              <Finished />
            </el-icon><template #title>盘点管理</template></el-menu-item>
          <el-menu-item index="/reports" v-if="hasPermission('reports')"><el-icon>
              <DataAnalysis />
            </el-icon><template #title>报表AI分析</template></el-menu-item>
          <el-menu-item index="/user" v-if="hasPermission('system')"><el-icon>
              <Avatar />
            </el-icon><template #title>账号管理</template></el-menu-item>
          <el-menu-item index="/system" v-if="hasPermission('system')"><el-icon>
              <Setting />
            </el-icon><template #title>系统设置</template></el-menu-item>
        </el-menu>
        <button class="collapse-control" @click="toggleSidebar" :aria-label="isCollapse ? '展开菜单' : '收起菜单'">
          <el-icon>
            <component :is="isCollapse ? Expand : Fold" />
          </el-icon>
          <span class="collapse-text">收起菜单</span>
        </button>
      </el-aside>

      <el-container>
        <el-header class="header">
          <div class="header-left">
            <span class="header-title">{{ route.meta.title || 'WMS' }}</span>
          </div>
          <div class="header-actions">
            <el-dropdown>
              <button class="user-menu" type="button">
                <span class="user-avatar"><el-icon>
                    <Avatar />
                  </el-icon></span>
                <span class="user-name">{{ username }}</span>
                <el-icon class="user-arrow">
                  <ArrowDown />
                </el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="handleLogout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </el-header>
        <TagsView />
        <el-main class="main" :class="{ 'main-chat-ai': route.path === '/chatAI' }">
          <router-view v-slot="{ Component }">
            <transition name="fade" mode="out-in">
              <component :is="Component" />
            </transition>
          </router-view>
        </el-main>
      </el-container>
    </el-container>

    <router-view v-else-if="route.path === '/login'" />
    <div v-else class="auth-redirecting"></div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElNotification } from 'element-plus'
import { hasPermission } from './utils/permission.js'
import { cancelPendingRequests, clearAuthAndRedirect } from './utils/axios.js'
import { closeNotificationSocket, connectNotificationSocket } from './utils/notificationSocket.js'
import { getUnreadNotificationCount } from './api/notification.js'
import TagsView from './components/TagsView.vue'
import {
  ArrowDown,
  Avatar,
  Box,
  ChatDotRound,
  DataAnalysis,
  Download,
  Expand,
  Finished,
  Fold,
  Location,
  Money,
  OfficeBuilding,
  Refresh,
  Setting,
  ShoppingCart,
  Tickets,
  Upload,
  User,
  UserFilled
} from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const activeMenu = ref(route.path)
const username = ref('管理员')
const isLoggedIn = ref(false)
const isCollapse = ref(false)
const isAsideAnimating = ref(false)
let asideAnimationTimer = null
const asideWidth = computed(() => (isCollapse.value ? '64px' : '208px'))
let activeNotification = null
let unreadSummaryChecking = false

const toggleSidebar = () => {
  clearTimeout(asideAnimationTimer)
  isAsideAnimating.value = true
  isCollapse.value = !isCollapse.value
  asideAnimationTimer = setTimeout(() => {
    isAsideAnimating.value = false
  }, 260)
}

const clearLoginState = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('username')
  localStorage.removeItem('roles')
  localStorage.removeItem('userId')
  sessionStorage.clear()
  closeNotificationSocket()
  activeNotification?.close?.()
  activeNotification = null
  isLoggedIn.value = false
}

const showBusinessNotification = (payload) => {
  activeNotification?.close?.()
  activeNotification = ElNotification({
    title: payload.title || '业务通知',
    message: payload.content || '',
    type: payload.level || 'info',
    duration: 6000,
    onClick: () => {
      if (payload.route) router.push(payload.route)
    }
  })
  window.dispatchEvent(new CustomEvent('wms-notification-updated', { detail: payload }))
}

const showUnreadSummary = async () => {
  const token = localStorage.getItem('token')
  if (!token || unreadSummaryChecking) return

  const userKey = localStorage.getItem('userId') || localStorage.getItem('username') || 'current'
  const summaryKey = `wms-unread-summary:${userKey}:${token.slice(-12)}`
  if (sessionStorage.getItem(summaryKey)) return

  unreadSummaryChecking = true
  sessionStorage.setItem(summaryKey, '1')
  try {
    const count = Number(await getUnreadNotificationCount())
    if (count > 0) {
      activeNotification?.close?.()
      activeNotification = ElNotification({
        title: '未读通知',
        message: `你有 ${count} 条未读通知，已放在仪表盘消息通知中。`,
        type: 'warning',
        duration: 8000,
        onClick: () => router.push('/dashboard')
      })
    }
  } catch (error) {
    sessionStorage.removeItem(summaryKey)
  } finally {
    unreadSummaryChecking = false
  }
}

const syncNotificationSocket = () => {
  const token = localStorage.getItem('token')
  if (token) {
    connectNotificationSocket(showBusinessNotification)
  } else {
    closeNotificationSocket()
  }
}

const refreshState = () => {
  activeMenu.value = route.path
  isLoggedIn.value = !!localStorage.getItem('token')
  username.value = localStorage.getItem('username') || '管理员'
  if (route.meta?.title) document.title = `${route.meta.title} - WMS 仓储管理`
  syncNotificationSocket()
  if (isLoggedIn.value && route.path !== '/login') {
    showUnreadSummary()
  }
}

const handleLogout = async () => {
  cancelPendingRequests()
  clearLoginState()
  clearAuthAndRedirect()
  if (route.path !== '/login') {
    await router.replace('/login')
  }
}

const handleAuthCleared = () => {
  clearLoginState()
  if (route.path !== '/login') router.replace('/login')
}

const handleStorageChange = (event) => {
  if (event.key === 'token' && !event.newValue) {
    handleAuthCleared()
  }
}

onMounted(() => {
  refreshState()
  window.addEventListener('wms-auth-cleared', handleAuthCleared)
  window.addEventListener('storage', handleStorageChange)
})

onBeforeUnmount(() => {
  clearTimeout(asideAnimationTimer)
  closeNotificationSocket()
  activeNotification?.close?.()
  window.removeEventListener('wms-auth-cleared', handleAuthCleared)
  window.removeEventListener('storage', handleStorageChange)
})

watch(() => route.path, refreshState)
</script>

<style>
* {
  box-sizing: border-box;
}

html,
body,
#app {
  margin: 0;
  width: 100%;
  height: 100%;
  font-family: Inter, "PingFang SC", "Microsoft YaHei", Arial, sans-serif;
  color: #1f2937;
}

.layout {
  height: 100vh;
  background: #f2f3f5;
}

.aside {
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  background: #fff;
  border-right: 1px solid #e5e6eb;
  overflow: hidden;
  transition: width .24s cubic-bezier(.22, 1, .36, 1), box-shadow .24s ease;
  will-change: width;
  contain: layout paint;
}

.aside.is-animating {
  pointer-events: none;
}

.brand {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border-bottom: 1px solid #eef0f3;
  color: #1677ff;
  font-size: 17px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
}

.brand-icon {
  width: 22px;
  height: 22px;
  flex: 0 0 22px;
  font-size: 22px;
  transition: transform .24s cubic-bezier(.22, 1, .36, 1);
}

.brand-title,
.collapse-text {
  overflow: hidden;
  white-space: nowrap;
  opacity: 1;
  max-width: 140px;
  transform: translateX(0);
  transition: opacity .16s ease, max-width .22s cubic-bezier(.22, 1, .36, 1), transform .22s cubic-bezier(.22, 1, .36, 1);
}

.side-menu {
  flex: 1;
  border-right: 0 !important;
  padding: 8px 0;
  overflow-y: auto;
  overflow-x: hidden;
  transition: width .24s cubic-bezier(.22, 1, .36, 1);
}

.side-menu .el-menu-item {
  height: 42px;
  margin: 4px 8px;
  border-radius: 6px;
  color: #4e5969;
  transition: background-color .16s ease, color .16s ease, padding .24s cubic-bezier(.22, 1, .36, 1), width .24s cubic-bezier(.22, 1, .36, 1);
}

.side-menu .el-menu-item .el-icon {
  width: 20px;
  height: 20px;
  flex: 0 0 20px;
  margin-right: 10px;
  transition: margin .24s cubic-bezier(.22, 1, .36, 1), transform .24s cubic-bezier(.22, 1, .36, 1);
}

.side-menu .el-menu-item:hover {
  background: #eef6ff;
  color: #1677ff;
}

.side-menu .el-menu-item.is-active {
  background: #e8f3ff;
  color: #1677ff;
  font-weight: 600;
}

.collapse-control {
  height: 46px;
  border: 0;
  border-top: 1px solid #eef0f3;
  background: #fff;
  color: #4e5969;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  cursor: pointer;
  transition: background-color .16s ease, color .16s ease;
}

.collapse-control .el-icon {
  width: 18px;
  height: 18px;
  flex: 0 0 18px;
  transition: transform .24s cubic-bezier(.22, 1, .36, 1);
}

.collapse-control:hover {
  color: #1677ff;
  background: #f7f8fa;
}

.aside .el-menu--collapse {
  width: 64px;
}

.aside .el-menu--collapse .el-menu-item {
  width: 48px;
  min-width: 48px;
  padding: 0 !important;
  justify-content: center;
}

.aside .el-menu--collapse .el-menu-item .el-icon {
  margin: 0;
  transform: scale(1.04);
}

.aside .el-menu--collapse .el-tooltip__trigger {
  justify-content: center;
  padding: 0 !important;
}

.aside.is-collapsed .brand {
  justify-content: center;
  gap: 0;
}

.aside.is-collapsed .brand-title,
.aside.is-collapsed .collapse-text {
  opacity: 0;
  max-width: 0;
  transform: translateX(-8px);
}

.aside.is-collapsed .collapse-control {
  gap: 0;
}

.aside.is-collapsed .collapse-control .el-icon {
  transform: rotate(180deg);
}

.aside::-webkit-scrollbar,
.side-menu::-webkit-scrollbar {
  width: 0;
  height: 0;
}

.header {
  height: 56px;
  padding: 0 20px;
  background: #fff;
  border-bottom: 1px solid #e5e6eb;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user-menu {
  height: 34px;
  border: 0;
  border-radius: 18px;
  background: transparent;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0 10px 0 6px;
  color: #4e5969;
  cursor: pointer;
  font: inherit;
  outline: none;
  transition: background-color .15s ease, color .15s ease;
}

.user-menu:hover,
.user-menu:focus-visible {
  background: #f2f6fc;
  color: #1677ff;
}

.user-avatar {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: #eef6ff;
  color: #1677ff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
}

.user-name {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 500;
}

.user-arrow {
  font-size: 12px;
  color: #8c8c8c;
}

.user-menu:hover .user-arrow,
.user-menu:focus-visible .user-arrow {
  color: #1677ff;
}

.main {
  padding: 0 !important;
  height: calc(100vh - 100px);
  overflow: auto;
  background: #f2f3f5;
}

.main-chat-ai {
  overflow: hidden;
  background: #fff;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity .15s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

.auth-redirecting {
  width: 100%;
  height: 100%;
  background: #f2f3f5;
}
</style>

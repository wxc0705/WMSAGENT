import { createRouter, createWebHistory } from "vue-router";
import {
  getFirstAccessibleRoute,
  hasPagePermission,
  loadPermissions,
  resolveFirstAccessibleRoute,
} from "./utils/permission.js";

const routes = [
  { path: "/", redirect: "/dashboard" },
  {
    path: "/login",
    name: "Login",
    component: () => import("./pages/Login/index.vue"),
    meta: { title: "登录", requiresAuth: false },
  },
  {
    path: "/dashboard",
    name: "Dashboard",
    component: () => import("./pages/Dashboard/index.vue"),
    meta: { title: "AI 仪表盘" },
  },
  {
    path: "/chatAI",
    name: "ChatAI",
    component: () => import("./pages/ChatAI/index.vue"),
    meta: { title: "AI 助手" },
  },
  {
    path: "/agentTrace",
    name: "AgentTrace",
    component: () => import("./pages/AgentTrace/index.vue"),
    meta: { title: "Agent Trace" },
  },
  {
    path: "/supplier",
    name: "Supplier",
    component: () => import("./pages/Supplier/index.vue"),
    meta: { title: "供应商管理" },
  },
  {
    path: "/customer",
    name: "Customer",
    component: () => import("./pages/Customer/index.vue"),
    meta: { title: "客户管理" },
  },
  {
    path: "/warehouse",
    name: "Warehouse",
    component: () => import("./pages/Warehouse/index.vue"),
    meta: { title: "仓库管理" },
  },
  {
    path: "/location",
    name: "Location",
    component: () => import("./pages/Location/index.vue"),
    meta: { title: "库位管理" },
  },
  {
    path: "/product",
    name: "Product",
    component: () => import("./pages/Product/index.vue"),
    meta: { title: "商品管理" },
  },
  {
    path: "/purchase",
    name: "Purchase",
    component: () => import("./pages/Purchase/index.vue"),
    meta: { title: "采购AI管理" },
  },
  {
    path: "/sales",
    name: "Sales",
    component: () => import("./pages/Sales/index.vue"),
    meta: { title: "销售AI管理" },
  },
  {
    path: "/inventoryTransfer",
    name: "InventoryTransfer",
    component: () => import("./pages/InventoryTransfer/index.vue"),
    meta: { title: "库存调拨" },
  },
  {
    path: "/inventory",
    name: "Inventory",
    component: () => import("./pages/Inventory/index.vue"),
    meta: { title: "库存AI台账" },
  },
  {
    path: "/inventoryCheck",
    name: "InventoryCheck",
    component: () => import("./pages/InventoryCheck/index.vue"),
    meta: { title: "盘点管理" },
  },
  {
    path: "/stockInApproval",
    name: "StockInApproval",
    component: () => import("./pages/StockInApproval/index.vue"),
    meta: { title: "入库单处理" },
  },
  {
    path: "/stockOutApproval",
    name: "StockOutApproval",
    component: () => import("./pages/StockOutApproval/index.vue"),
    meta: { title: "出库单处理" },
  },
  {
    path: "/system",
    name: "System",
    component: () => import("./pages/System/index.vue"),
    meta: { title: "系统设置" },
  },
  {
    path: "/reports",
    name: "Reports",
    component: () => import("./pages/Reports/index.vue"),
    meta: { title: "报表AI分析" },
  },
  {
    path: "/user",
    name: "UserManagement",
    component: () => import("./pages/UserManagement/UserManagement.vue"),
    meta: { title: "账号管理" },
  },
  {
    path: "/:pathMatch(.*)*",
    name: "NotFound",
    redirect: () => getFirstAccessibleRoute(),
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach(async (to, from, next) => {
  const requiresAuth = to.meta.requiresAuth !== false;
  const token = localStorage.getItem("token");

  if (requiresAuth && !token) {
    next("/login");
    return;
  }

  if (token && to.path === "/login") {
    next(await resolveFirstAccessibleRoute());
    return;
  }

  if (token) {
    try {
      await loadPermissions();
    } catch (error) {
      next("/login");
      return;
    }
  }

  if (token && to.name && !hasPagePermission(String(to.name))) {
    const fallbackRoute = getFirstAccessibleRoute();
    next(to.path === fallbackRoute ? "/login" : fallbackRoute);
    return;
  }

  next();
});

export default router;

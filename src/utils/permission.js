import request from "./axios.js";
import { unwrapResult } from "./apiResult.js";

const pageAliasMap = {
  dashboard: "dashboard",
  Dashboard: "dashboard",
  chatai: "chatAI",
  chatAI: "chatAI",
  ChatAI: "chatAI",
  agent: "chatAI",
  agenttrace: "agentTrace",
  agentTrace: "agentTrace",
  AgentTrace: "agentTrace",
  supplier: "supplier",
  customer: "customer",
  product: "product",
  purchase: "purchase",
  sales: "sales",
  inventorytransfer: "inventoryTransfer",
  inventoryTransfer: "inventoryTransfer",
  inventory: "inventory",
  inventorycheck: "inventoryCheck",
  inventoryCheck: "inventoryCheck",
  stockinapproval: "stockInApproval",
  stockInApproval: "stockInApproval",
  stockoutapproval: "stockOutApproval",
  stockOutApproval: "stockOutApproval",
  system: "system",
  reports: "reports",
  warehouse: "warehouse",
  location: "location",
  user: "system",
  usermanagement: "system",
  UserManagement: "system",
};

let permissionSnapshot = null;
let loadingPromise = null;
let loadedToken = "";

const normalizePage = (page) => {
  const text = String(page || "");
  return pageAliasMap[text] || pageAliasMap[text.toLowerCase()] || text;
};

export const clearPermissionCache = () => {
  permissionSnapshot = null;
  loadingPromise = null;
  loadedToken = "";
};

export const loadPermissions = async (force = false) => {
  const token = localStorage.getItem("token") || "";
  if (!token) {
    clearPermissionCache();
    return null;
  }
  if (!force && permissionSnapshot && loadedToken === token) {
    return permissionSnapshot;
  }
  if (!force && loadingPromise && loadedToken === token) {
    return loadingPromise;
  }

  loadedToken = token;
  loadingPromise = request.get("/permissions/me").then((response) => {
    permissionSnapshot = unwrapResult(response, null);
    return permissionSnapshot;
  }).finally(() => {
    loadingPromise = null;
  });
  return loadingPromise;
};

const currentPermissions = () => permissionSnapshot?.permissions || {};

export const hasPagePermission = (page) => {
  const normalizedPage = normalizePage(page);
  return Boolean(currentPermissions()[normalizedPage]);
};

export const hasActionPermission = (page, action) => {
  const normalizedPage = normalizePage(page);
  const actions = currentPermissions()[normalizedPage] || [];
  return actions.includes(action);
};

export const hasPermission = (permission) => {
  if (permission.includes(":")) {
    const [page, action] = permission.split(":");
    return hasActionPermission(page, action);
  }
  return hasPagePermission(permission);
};

export const getFirstAccessibleRoute = () => (
  permissionSnapshot?.firstAccessibleRoute || "/login"
);

export const resolveFirstAccessibleRoute = async () => {
  await loadPermissions();
  return getFirstAccessibleRoute();
};

window.addEventListener("wms-auth-cleared", clearPermissionCache);

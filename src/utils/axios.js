import axios from "axios";
import { ElMessage } from "element-plus";

const instance = axios.create({
  baseURL: "/api",
  timeout: 10000,
});

const pendingControllers = new Set();
let authClearing = false;

export const cancelPendingRequests = () => {
  pendingControllers.forEach((controller) => controller.abort("auth-cleared"));
  pendingControllers.clear();
};

export const clearAuthAndRedirect = () => {
  if (authClearing) return;
  authClearing = true;
  cancelPendingRequests();
  localStorage.removeItem("token");
  localStorage.removeItem("username");
  localStorage.removeItem("roles");
  localStorage.removeItem("userId");
  sessionStorage.clear();
  window.dispatchEvent(new Event("wms-auth-cleared"));
};

instance.interceptors.request.use(
  (config) => {
    const controller = new AbortController();
    pendingControllers.add(controller);
    config.signal = controller.signal;
    config.__controller = controller;

    const token = localStorage.getItem("token");
    if (token) {
      authClearing = false;
      config.headers.Authorization = `Bearer ${token}`;
    } else if (!config.url?.includes("/user/login")) {
      controller.abort("auth-cleared");
    }
    return config;
  },
  (error) => Promise.reject(error),
);

instance.interceptors.response.use(
  (response) => {
    const controller = response.config?.__controller;
    if (controller) {
      pendingControllers.delete(controller);
    }
    const body = response.data;
    if (body && typeof body.code === "number" && body.code !== 200) {
      if (body.code === 401) {
        if (!authClearing) {
          ElMessage.error(body.message || "登录状态已过期，请重新登录");
        }
        clearAuthAndRedirect();
        return Promise.reject(new Error(body.message || "登录状态已过期"));
      }
      ElMessage.error(body.message || "请求失败");
      return Promise.reject(new Error(body.message || "请求失败"));
    }
    return response;
  },
  (error) => {
    const controller = error.config?.__controller;
    if (controller) {
      pendingControllers.delete(controller);
    }

    if (error.code === "ERR_CANCELED" || axios.isCancel(error)) {
      return Promise.reject(
        Object.assign(new Error("request aborted"), { __aborted: true }),
      );
    }

    const { response } = error;
    const message = response?.data?.message;

    if (response) {
      if (response.status === 401) {
        if (!authClearing) {
          ElMessage.error(message || "登录状态已过期，请重新登录");
        }
        clearAuthAndRedirect();
      } else if (response.status === 403) {
        ElMessage.error(message || "当前角色无权执行此操作");
      } else if (response.status === 404) {
        ElMessage.error(message || "请求的接口不存在");
      } else {
        ElMessage.error(message || `请求失败：${response.status}`);
      }
    } else if (error.message?.includes("timeout")) {
      ElMessage.error("网络请求超时，请稍后重试");
    } else if (error.message?.includes("Network Error")) {
      ElMessage.error("网络连接失败，请检查后端服务是否启动");
    } else {
      ElMessage.error(error.message || "请求失败");
    }

    return Promise.reject(error);
  },
);

export default instance;

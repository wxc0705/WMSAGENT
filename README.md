# 🏭 仓库管理系统 (WMS)

> 基于 Vue 3 + Element Plus 构建的智能化仓库管理系统前端，集成 AI 分析能力，覆盖采购、销售、库存、调拨、盘点等全流程管理。

---

## ✨ 核心特性

### 🤖 AI 智能分析
- **AI 仪表盘** — 实时展示库存预警、补货建议、销售风险等 AI 分析结果
- **AI 助手** — 支持流式响应的智能对话助手，可查询业务数据、生成报表分析
- **AI 采购管理** — 智能补货建议，自动计算建议采购量
- **AI 销售管理** — 库存风险预警，销售趋势分析
- **AI 报表分析** — 自动生成经营报表的 AI 总结与解读
- **Agent Trace** — AI Agent 执行轨迹追踪与调试

### 📦 核心业务模块

| 模块 | 说明 |
|------|------|
| **供应商管理** | 供应商信息维护、合作记录管理 |
| **客户管理** | 客户档案管理、销售记录关联 |
| **商品管理** | 商品/SKU 信息管理，支持分类与编码 |
| **仓库管理** | 多仓库配置管理 |
| **库位管理** | 仓库内库位精细化管理 |

### 🔄 库存运营

| 模块 | 说明 |
|------|------|
| **库存 AI 台账** | 实时库存查询，AI 智能分析库存状态 |
| **库存调拨** | 仓库间/库位间库存调拨管理 |
| **盘点管理** | 库存盘点计划、执行与差异处理 |
| **入库单处理** | 入库单据审批与处理 |
| **出库单处理** | 出库单据审批与处理 |

### ⚙️ 系统管理

| 模块 | 说明 |
|------|------|
| **账号管理** | 用户账号创建、角色分配、权限控制 |
| **系统设置** | 系统参数配置、字典管理 |

### 🎨 通用能力

- **权限控制** — 基于页面的细粒度权限管理，支持页面级 + 操作级权限
- **数据导出** — 支持多格式数据导出
- **AI 缓存** — 前端缓存 AI 分析结果，减少重复请求
- **实时通知** — WebSocket 实时消息推送
- **响应式布局** — 适配多种屏幕尺寸

---

## 🛠️ 技术栈

| 技术 | 版本 | 用途 |
|------|------|------|
| Vue | 3.5 | 前端框架 |
| Vite | 8.0 | 构建工具 |
| Vue Router | 4.6 | 路由管理 |
| Element Plus | 2.13 | UI 组件库 |
| Axios | 1.15 | HTTP 请求 |
| ECharts | 6.0 | 数据可视化 |

---

## 📂 项目结构

```
src/
├── api/                    # API 接口层
│   ├── agent.js            #   AI Agent 接口（流式对话、文档上传、场景分析）
│   ├── customer.js         #   客户管理接口
│   ├── dashboard.js        #   仪表盘接口
│   ├── export.js           #   数据导出接口
│   ├── inventory.js        #   库存管理接口
│   ├── inventoryTransfer.js#   库存调拨接口
│   ├── location.js         #   库位管理接口
│   ├── notification.js     #   通知接口
│   ├── product.js          #   商品管理接口
│   ├── purchase.js         #   采购管理接口
│   ├── reports.js          #   报表接口
│   ├── sales.js            #   销售管理接口
│   ├── stockIn.js          #   入库接口
│   ├── stockInApproval.js  #   入库审批接口
│   ├── stockOut.js         #   出库接口
│   ├── stockOutApproval.js #   出库审批接口
│   ├── stockTake.js        #   盘点接口
│   ├── supplier.js         #   供应商接口
│   ├── system.js           #   系统设置接口
│   ├── user.js             #   用户管理接口
│   └── warehouse.js        #   仓库管理接口
├── components/             # 通用组件
│   ├── AiInsightCard.vue   #   AI 分析卡片组件（异常提醒 + 建议 + 详情抽屉）
│   ├── AiMarkdown.vue      #   AI Markdown 渲染组件
│   ├── BaseDialog.vue      #   基础对话框
│   ├── CommonDialog.vue    #   通用对话框
│   ├── CommonTable.vue     #   通用表格
│   ├── ExportButton.vue    #   导出按钮
│   └── TagsView.vue        #   标签导航
├── hooks/                  # 组合式 API
│   ├── useAiAnalysis.js    #   AI 分析 Hook（含缓存逻辑）
│   └── useTable.js         #   表格操作 Hook
├── pages/                  # 页面组件（18 个业务页面）
│   ├── AgentTrace/         #   Agent 追踪页面
│   ├── ChatAI/             #   AI 助手页面
│   ├── Customer/           #   客户管理页面
│   ├── Dashboard/          #   AI 仪表盘页面
│   ├── Inventory/          #   库存台账页面
│   ├── InventoryCheck/     #   盘点管理页面
│   ├── InventoryTransfer/  #   库存调拨页面
│   ├── Location/           #   库位管理页面
│   ├── Login/              #   登录页面
│   ├── Product/            #   商品管理页面
│   ├── Purchase/           #   采购管理页面
│   ├── Reports/            #   报表分析页面
│   ├── Sales/              #   销售管理页面
│   ├── StockInApproval/    #   入库单处理页面
│   ├── StockOutApproval/   #   出库单处理页面
│   ├── Supplier/           #   供应商管理页面
│   ├── System/             #   系统设置页面
│   ├── UserManagement/     #   账号管理页面
│   └── Warehouse/          #   仓库管理页面
├── utils/                  # 工具函数
│   ├── aiAnalysisCache.js  #   AI 分析缓存工具
│   ├── apiResult.js        #   API 结果解析
│   ├── axios.js            #   Axios 实例（拦截器、认证、错误处理）
│   ├── date.js             #   日期格式化工具
│   ├── echarts.js          #   ECharts 初始化工具
│   ├── fieldAlias.js       #   字段别名读取
│   ├── notificationSocket.js#  WebSocket 通知
│   ├── permission.js       #   权限管理工具
│   └── requestParams.js    #   请求参数处理
├── App.vue                 # 根组件
├── main.js                 # 入口文件（Element Plus 全局注册）
└── router.js               # 路由配置（含导航守卫、权限校验）
```

---

## 🚀 快速开始

### 环境要求

- **Node.js** >= 18.x
- **npm** >= 9.x

### 安装与运行

```bash
# 1. 克隆项目（根据实际仓库地址替换）
git clone <your-repo-url>
cd vuemysql

# 2. 安装依赖
npm install

# 3. 启动开发服务器（默认端口 3000）
npm run dev

# 4. 构建生产环境
npm run build

# 5. 预览生产构建
npm run preview
```

### 后端代理配置

开发环境下，前端请求通过 Vite 代理转发到后端服务：

```js
// vite.config.js
server: {
  port: 3000,
  proxy: {
    '/api': {
      target: 'http://127.0.0.1:9090',  // 后端 API 地址
      changeOrigin: true
    },
    '/ws': {
      target: 'ws://127.0.0.1:9090',    // WebSocket 地址
      changeOrigin: true,
      ws: true
    }
  }
}
```

---

## 🔐 权限体系

系统采用**页面级 + 操作级**双层权限控制：

- **页面权限** — 控制用户可访问的功能页面（如供应商管理、采购管理等）
- **操作权限** — 控制页面内的具体操作（如新增、编辑、删除、审核等）

权限数据由后端 `/api/permissions/me` 接口返回，前端在路由导航守卫中完成鉴权，无权限页面自动跳转。

---

## 🤖 AI 能力详解

### 1. AI 仪表盘
- 自动加载库存异常、销售风险、经营建议
- 展示关键指标（异常商品数、缺口库存、补货建议等）
- 支持**查看详情**抽屉，展示完整 AI 分析报告

### 2. AI 助手（ChatAI）
- 基于流式响应（SSE）的实时对话
- 支持对话历史管理（新建/删除会话）
- 支持文件上传分析

### 3. 场景化 AI 分析
| 场景 | API | 说明 |
|------|-----|------|
| 库存分析 | `/agent/scene/inventory/analyze` | 库存状态智能诊断 |
| 采购补货 | `/agent/scene/purchase/replenishment` | 自动计算建议采购量 |
| 销售风险 | `/agent/scene/sales/stock-risk` | 库存缺口与超卖预警 |
| 报表解读 | `/agent/scene/reports/summary` | 经营数据 AI 总结 |
| 仪表盘告警 | `/agent/scene/dashboard/alerts` | 全局异常汇总 |

### 4. Agent Trace
- 追踪 AI Agent 执行过程
- 查看每步推理依据与中间结果
- 便于调试和审计

### 5. AI 分析缓存
- 前端自动缓存 AI 分析结果
- 显示缓存时间，支持手动刷新
- 减少重复请求，提升响应速度

---

## 📄 许可

基于项目实际许可证，所有权利归原作者所有。

---

## 👤 作者

如有问题或建议，欢迎提交 Issue 或 Pull Request。

# WMS Agent - AI 智能仓库管理系统

基于 **Spring Boot 3.2 + Vue 3 + MySQL 8 + Ollama** 的全栈仓库管理系统，集成了 AI Agent 自然语言交互、NL2SQL 智能查询、库存智能预警和 RAG 知识增强。

## 项目架构

```
WMSAGENT/
├── mysql/          # Java 后端服务 (Spring Boot 3.2 + MyBatis 3)
├── vuemysql/       # Vue 3 前端 (Vite + Element Plus + ECharts)
└── reranker/       # Python Reranker 服务 (FastAPI + BCE-Reranker)
```

| 模块 | 技术栈 | 分支 | 说明 |
|------|--------|------|------|
| 后端 | Java 21 / Spring Boot 3.2 / MyBatis 3.0.3 / MySQL 8.2 | `wms-agent-ai-assistant` | RESTful API、JWT 鉴权、RBAC 权限、Agent 智能体 |
| 前端 | Vue 3 / Vite / Element Plus / ECharts 6 | `vue-frontend` | 管理面板、数据可视化、AI 对话界面 |
| Reranker | Python 3.11 / FastAPI / BCE-Reranker | `reranker-service` | RAG 检索结果重排序 |

## 核心功能

### 基础业务
- **商品管理** — SKU 编码、条码、分类、品牌、规格、安全库存
- **仓库库位** — 多仓库、多库位、混放控制、库位占用管理
- **供应商/客户** — 编码、等级、结算方式、活跃度管理
- **采购管理** — 采购订单 → 审核 → 入库 → 入库单追踪
- **销售管理** — 销售订单 → 审核 → 出库 → 缺货自动调拨
- **库存管理** — 实时库存、锁定库存、可用库存、库存流水
- **入库/出库** — 入库上架、出库拣货、审批流程
- **调拨管理** — 跨库位调拨、销售缺货自动调拨
- **盘点管理** — 盘点单创建 → 审批 → 差异确认 → 库存调整

### AI Agent 智能体
- **自然语言查询** — 用中文对话查询库存、订单、流水
- **NL2SQL** — 自然语言自动生成 SQL 并执行
- **RAG 知识增强** — 基于向量数据库的数据库 Schema 检索
- **Agent Trace** — 完整记录 Agent 推理链路、SQL 生成过程
- **智能预警** — 低库存、订单超期自动通知

## 快速开始

### 环境要求
- **JDK 21** / **Node.js 18+** / **Python 3.11+**
- **MySQL 8.0+** / **Ollama**（本地 LLM 服务）
- **Maven 3.8+**（后端构建）

### 1. 数据库初始化

```bash
# 导入数据库 Schema
mysql -u root -p < mysql/src/main/resources/schema/agent_stage1_schema.sql
mysql -u root -p < mysql/src/main/resources/schema/wms_core_constraints.sql
mysql -u root -p < mysql/src/main/resources/schema/security/rbac_schema.sql
```

### 2. 启动后端

```bash
cd mysql
cp .env.example .env          # 编辑 .env 填写数据库连接信息
mvn spring-boot:run           # 默认端口 8080
```

`.env` 配置示例（参考 `.env.example`）：
```env
DB_HOST=localhost
DB_PORT=3306
DB_NAME=warehouse
DB_USER=root
DB_PASS=your_password
JWT_SECRET=your_jwt_secret_key
OLLAMA_HOST=http://localhost:11434
```

### 3. 启动前端

```bash
cd vuemysql
npm install
npm run dev                   # 默认端口 5173
```

### 4. 启动 Reranker 服务（可选，用于 RAG 增强）

```bash
cd reranker
pip install fastapi uvicorn sentence-transformers torch
python server.py              # 端口 8008
```

或使用 Docker：
```bash
cd reranker
docker build -t wms-reranker .
docker run -p 8008:8008 wms-reranker
```

## API 接口

后端启动后访问 Swagger 文档：`http://localhost:8080/doc.html`

### 主要接口模块

| 模块 | 路径前缀 | 说明 |
|------|----------|------|
| 商品 | `/api/products` | CRUD、筛选、库存关联 |
| 仓库 | `/api/warehouses` | 仓库 CRUD、库位管理 |
| 供应商 | `/api/suppliers` | CRUD、供应链管理 |
| 客户 | `/api/customers` | CRUD、客户等级 |
| 采购 | `/api/purchase` | 订单 CRUD、审核、入库追踪 |
| 销售 | `/api/sales` | 订单 CRUD、审核、出库追踪 |
| 库存 | `/api/inventory` | 实时库存、流水查询 |
| 入库 | `/api/stock-in` | 入库单、审批、确认 |
| 出库 | `/api/stock-out` | 出库单、审批、确认 |
| 调拨 | `/api/inventory-transfer` | 调拨单、缺货申请 |
| 盘点 | `/api/stock-take` | 盘点创建、审批、差异确认 |
| 用户 | `/api/users` | 用户管理、JWT 认证 |
| 导出 | `/api/export/{type}` | CSV 导出（13 种数据类型） |
| Agent AI | `/api/agent/chat` | AI 对话、智能查询 |
| Agent Trace | `/api/agent/trace` | Agent 推理链路追踪 |

## 技术亮点

- **乐观锁并发控制** — 用户 auth_version、库存 CAS 更新
- **RBAC 权限模型** — 角色-权限-资源三级授权
- **Redis 分布式锁** — 库存扣减并发安全
- **乐观锁 + 软删除** — 关联数据删除校验
- **WebSocket 实时通知** — 订单审批、库存预警推送
- **N+1 查询优化** — 销售单缺货调拨状态 1 次 JOIN 替代 6 次子查询
- **CSV 导出** — 反射通用导出，UTF-8 BOM 兼容 Excel
- **雪花算法 ID** — 分布式唯一 ID 生成

## Agent 文档

详细的数据库说明、SQL 示例和 Agent/RAG 材料见：[docs/agent/](docs/agent/)

## License

MIT

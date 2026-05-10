# WMS Agent 使用文档

## 功能范围

WMS Agent 提供四类问答链路：

- `general_chat`：助手能力说明、使用引导、域外拒答。
- `business_sql`：查询当前业务数据，例如库存、入库、出库、采购、销售、库位、供应商和客户。
- `rag_chat`：查询知识库文档中的流程、规则、字段含义和系统说明。
- `analysis_advice`：先查询真实业务数据，再基于结果生成原因分析、风险判断或补货/调拨建议。

## 启动依赖

基础依赖：

- JDK 21
- MySQL
- Redis
- RabbitMQ
- Ollama 聊天模型

可选依赖：

- Elasticsearch：用于 RAG 关键词检索。
- PostgreSQL + PGVector：用于向量检索。
- Embedding 模型：用于文档向量化。
- Reranker 服务：用于检索片段重排序。

## 配置方式

后端配置从 `mysql/.env` 读取。仓库只提交 `.env.example`，不要提交真实 `.env`。

使用步骤：

```powershell
cd mysql
Copy-Item .env.example .env
```

然后修改 `.env` 中的数据库、Redis、RabbitMQ、Ollama、Elasticsearch 和 PGVector 配置。

敏感配置要求：

- 不提交 `.env`。
- 不在 `application.yaml` 中写真实密码。
- `application.yaml` 只使用 `${ENV_NAME}` 占位符。
- 提交前运行敏感信息扫描，确认没有密码、Token、Secret 明文。

## 数据库初始化

Agent 相关表结构位于：

- `src/main/resources/schema/agent/agent_stage1_schema.sql`
- `src/main/resources/schema/agent/rag_pgvector_design.sql`

MyBatis Mapper 位于：

- `src/main/resources/mapper/agent/`

## 文档入库

RAG 文档入口会执行：

1. 文件类型和大小校验。
2. 文本读取。
3. 乱码修复和 HTML/高亮标签清洗。
4. 父子切片。
5. Elasticsearch 索引写入。
6. Embedding 生成和 PGVector 写入。

如果文档清洗后仍疑似乱码或 HTML 噪声过多，入库会失败并提示重新确认编码。

## SQL 查询链路

`business_sql` 和 `analysis_advice` 都会进入 SQL 生成链路：

1. 问题预处理，抽取查询意图、实体、筛选维度、输出维度。
2. 使用真实数据库 schema 和 RAG schema 片段构造上下文。
3. LLM 生成 SELECT SQL。
4. 可选读取模型返回的 `schemaCheck` 自检结果。
5. 后端执行 SQL 安全校验、表字段归属校验、修复计划校验。
6. 校验失败时把结构化错误反馈给模型重试。
7. SQL 执行成功后，由 LLM 基于查询结果生成自然语言回答。

注意：

- 缺少 `schemaCheck` 不会直接阻断执行，只会记录 trace 警告。
- 如果模型明确返回 `selfCheckPassed=false`、`risk=high`，或禁用字段仍在 SQL 中，会阻断执行。
- 后端校验才是最终安全边界。

## 路由评测集

路由评测集位于：

- `src/test/resources/agent/route-evaluation-cases.jsonl`

每条样例包含：

- `id`
- `group`
- `question`
- `memoryContext`
- `expectedRoute`
- `expectedBasis`
- `expectedConfidence`
- `reason`

覆盖场景：

- 通用问答
- 当前业务数据查询
- 流程规则问答
- 数据分析建议
- 流程 vs 数据查询边界
- 上下文指代
- 模糊问题追问

校验测试：

```powershell
mvn -Dtest=RouteEvaluationSetTest test
```

完整测试：

```powershell
mvn test
```

`OllamaEmbeddingServiceBatchTest` 依赖本地 Ollama embedding 服务，默认禁用；需要验证 embedding 时手动打开。

## Git 提交建议

建议不要直接推送到 `main`。按功能使用 feature branch：

- `feature/wms-agent-ai-assistant`
- `feature/sql-schema-validation`
- `feature/rag-quality-gate`
- `feature/route-evaluation`

单次提交建议保持一个清晰主题，例如：

```text
feat(agent): add WMS agent RAG and trace pipeline
feat(sql): add schema-aware SQL validation and repair
test(route): add route evaluation cases
docs(agent): add WMS agent usage guide
```

## 常见问题

### SQL 已生成但提示缺少 schemaCheck

这是模型没有返回结构化自检字段。当前逻辑只记录 trace 警告，不再阻断 SQL 后端校验。

### RAG 结果里出现 HTML 标签或 em 标签

文档入库和检索上下文都会清理 `<em>`、HTML 标签和控制字符。旧索引数据建议重新入库。

### 查询结果为空时如何回答

SQL 成功但结果为空时，应明确说明“没有符合条件的数据”，不能误导用户补充无关条件。

### 如何确认是否误路由

查看 `agent_trace` 和 `agent_trace_step`：

- `route_decision`：初始路由和置信度。
- `query_rewrite`：问题重写。
- `rag_retrieve`：RAG 检索结果。
- `business_sql_generate`：SQL 生成结果。
- `business_sql_validate`：SQL 校验结果。

# Java Agent 学习路线与当前项目补充图谱

本文档基于当前 WMS 后端项目整理，用来补充“Java 开发 Agent 的学习路线”。重点不是泛泛罗列概念，而是说明：学习 Agent 时除了框架、Prompt、Memory、ReAct、RAG、Function Calling、Trace 之外，还需要补哪些工程能力，为什么要补，以及这些能力在当前项目中分别对应哪些模块。

当前项目不是直接使用 Spring AI 或 LangChain4j 搭建的 Agent，而是通过自定义服务封装 Ollama、RAG、工具、text-to-SQL、固定业务场景和 Trace。因此学习时可以一边理解主流框架抽象，一边对照项目里的自研实现。

## 1. 你当前路线已经覆盖的核心内容

你已经写到的内容主要覆盖了 Agent 入门的四个基础阶段。

第一阶段是框架选型与基础搭建，包括 Spring AI、Spring Alibaba、LangChain4j、ChatClient、ChatModel，以及基本问答能力。

第二阶段是 Prompt Engineering，包括 System Prompt、User Prompt、Assistant 角色、Few-Shot 和 Chain-of-Thought。

第三阶段是 Agent 核心逻辑，包括上下文记忆管理 Memory 和 ReAct 模式。

第四阶段是 RAG 与 Function Calling，包括文档读取、清洗、切片、向量化、存入向量数据库、检索、组装 Prompt、调用模型回答。

第五阶段是可观测性与 Agent Trace。

这些内容是正确的，但是如果目标是做一个真正可落地的企业级 Agent 项目，还需要补充以下内容：

1. 模型接入层和模型治理。
2. 意图识别与路由分发。
3. 上下文预算和记忆污染控制。
4. 工具注册、权限、幂等和确认机制。
5. RAG 的检索策略、重排、元数据、版本和评测。
6. text-to-SQL 的业务口径、Schema 检索、SQL 安全和结果解释。
7. 固定 SQL 场景 Agent。
8. 业务安全、越权控制和数据隔离。
9. 流式响应、异常降级和用户体验。
10. Agent Trace、评测集、反馈闭环和回放。
11. 生产部署、性能、成本和稳定性。

## 2. 当前项目中的 Agent 总体结构

当前项目的 Agent 模块位于 `com.warehouse.agent` 包中。

核心模块如下：

1. `AgentController`：AI 聊天、文档上传、会话删除入口。
2. `AgentSceneController`：固定业务场景 AI 分析入口。
3. `AgentTraceController`：Agent Trace 查询入口。
4. `AgentChatService`：聊天主链路，负责路由、RAG、business_sql、analysis_advice、流式输出和 Trace。
5. `OllamaService`：调用聊天模型。
6. `OllamaEmbeddingService`：调用 embedding 模型。
7. `QueryRewriteService`：用户问题改写。
8. `RagIngestionService`：文档入库、切片、索引构建。
9. `AgentIndexService`：Elasticsearch 和 PGvector 检索、索引写入。
10. `RagRerankService`：RAG 检索结果重排。
11. `AgentMemoryService`：会话、消息、实体记忆。
12. `AgentToolRouter`：工具清单、工具 Schema、工具 Prompt。
13. `AgentToolRepository`：固定 SQL 查询工具的数据仓库。
14. `AgentTraceService`：Trace 和 Trace Step 记录。
15. `SqlExecutorService`：text-to-SQL 的只读执行、安全校验、Schema 上下文构造。

当前项目的 Agent 请求主要分为四条路线：

1. `general_chat`：普通对话、系统能力说明、域外拒答。
2. `rag_chat`：业务流程、规则、文档说明类问题。
3. `business_sql`：需要查询真实业务数据库的问题。
4. `analysis_advice`：需要先查真实业务数据，再做分析、建议、风险判断的问题。

这是你学习图谱中需要补充的一个重点：真实项目里不能只有“聊天 + RAG + 工具”，还必须有明确的路由层。否则用户问“库存不足怎么办”和“哪些商品库存不足”会混在一起，前者应该查流程文档，后者应该查数据库。

## 3. 第一阶段补充：框架选型不能只看 ChatClient

你写的第一阶段包含 Spring AI、Spring Alibaba、LangChain4j，以及 ChatClient 和 ChatModel，这是入门必需内容。

但还需要补充以下概念。

### 3.1 模型接入层

企业项目一般不应该在业务代码里直接散落模型调用。需要有统一模型接入层，用来处理：

1. 模型供应商切换。
2. 模型名称配置。
3. 超时时间。
4. 温度、上下文窗口、最大输出 token。
5. 流式和非流式调用。
6. 请求日志。
7. 失败降级。
8. 敏感信息过滤。

当前项目中对应的是 `OllamaService`。它封装了：

1. `/api/chat` 非流式调用。
2. `/api/chat` 流式调用。
3. system prompt 和 user prompt 组装。
4. options 参数，包括 `num_ctx`、`num_predict`、`temperature`。
5. `keep_alive`。
6. RestTemplate 超时配置。

如果以后要切换百炼、通义千问、OpenAI、DeepSeek 或其他服务，建议不要在业务代码里到处改，而是抽象一个统一接口，例如：

1. `ChatModelClient`：聊天模型统一接口。
2. `EmbeddingModelClient`：向量模型统一接口。
3. `RerankModelClient`：重排模型统一接口。
4. `ModelProviderProperties`：模型配置。

这样 Spring AI、LangChain4j、自研 RestTemplate 都可以挂到同一个接口后面。

### 3.2 模型配置治理

你已经提到通过 `yaml` 指定模型，这是必须的。但还应补充：

1. 不同任务使用不同模型。
2. 路由判断可以用小模型。
3. SQL 生成可以用稳定性更强的模型。
4. RAG 总结可以用长上下文模型。
5. embedding 必须保证维度一致。
6. rerank 模型和 embedding 模型是两个不同能力。
7. 流式输出模型和非流式模型的超时时间可以不同。

当前项目中已经通过 `application.yaml` 配置：

1. `ollama.model`。
2. `ollama.num-ctx`。
3. `ollama.num-predict`。
4. `ollama.temperature`。
5. `agent.embedding.model`。
6. `agent.rerank.model`。
7. `agent.chat.*` 检索数量和上下文裁剪参数。

后续可以补充模型任务分层配置，例如：

1. `agent.model.route`。
2. `agent.model.sql-generate`。
3. `agent.model.answer`。
4. `agent.model.summary`。
5. `agent.model.scene`。

### 3.3 ChatClient、ChatModel、EmbeddingModel、VectorStore 的边界

学习 Spring AI 时要区分几个抽象：

1. ChatModel：底层模型调用能力。
2. ChatClient：更高层的对话调用封装，可以组装 prompt、advisor、memory 等。
3. EmbeddingModel：文本向量化能力。
4. VectorStore：向量存储和相似度检索能力。
5. DocumentReader：读取不同格式文档。
6. TextSplitter：切片。
7. ToolCallback 或 FunctionCallback：工具调用。

当前项目虽然没有直接使用这些 Spring AI 类型，但有对应实现：

1. `OllamaService` 相当于 ChatModel/ChatClient 的自研封装。
2. `OllamaEmbeddingService` 相当于 EmbeddingModel。
3. `AgentIndexService` 相当于 VectorStore 的部分能力。
4. `DocumentReader` 是项目内自定义文档读取接口。
5. `ParentChildChunker` 是项目内自定义切片器。
6. `AgentTool` 和 `AgentToolRouter` 相当于工具注册与工具 Schema。

所以你学习框架时不要只背类名，要能映射到项目结构。

## 4. 第一阶段还应补充：流式响应

真实 AI 应用通常需要流式输出，否则用户会感觉接口卡死。

需要掌握：

1. SSE。
2. WebFlux Flux。
3. HTTP chunked streaming。
4. 前端逐字显示。
5. 流式过程中异常处理。
6. 流式结束标记。
7. 超时配置。

当前项目中 `AgentChatService.streamChatText` 返回 `AgentTextStream`，内部使用 `Flux<String>` 输出文本片段。

`OllamaService.streamWithSystemPrompt` 负责读取 Ollama 流式响应，每行解析 JSON，把 `message.content` 推给回调。

这说明你的学习路线里应该增加一小节：AI 接口不是普通同步 JSON 接口，聊天体验一般需要流式响应。

## 5. 第二阶段补充：Prompt 不只是写提示词

你已经写了 System Prompt、User Prompt、Assistant、Few-Shot、Chain-of-Thought。

但真实项目里 Prompt 还要补充这些内容。

### 5.1 Prompt 类型拆分

一个 Agent 项目通常不会只有一个大 prompt，而是有多类 prompt：

1. 路由 Prompt：判断问题走哪个链路。
2. 查询改写 Prompt：把用户问题改写成检索 query。
3. RAG 回答 Prompt：基于知识片段回答。
4. RAG 未命中 Prompt：说明缺少资料并引导用户补充。
5. SQL 计划 Prompt：规划业务口径。
6. SQL 生成 Prompt：根据 schema 生成 SQL。
7. SQL 修复 Prompt：根据校验错误修复 SQL。
8. 结果解释 Prompt：基于 SQL 结果生成自然语言。
9. 固定场景总结 Prompt：基于固定 SQL 结果总结异常和建议。
10. 记忆总结 Prompt：把多轮对话压缩成摘要。

当前项目中 `AgentChatService` 已经包含多类 prompt，尤其是 route、RAG、business_sql、general_chat。

学习时要重点理解：Prompt 是链路的一部分，不是单个字符串。

### 5.2 Prompt 输出格式约束

Agent 中很多步骤需要模型返回结构化 JSON，例如：

1. 路由结果。
2. SQL 计划。
3. 工具调用参数。
4. recommendedActions。
5. 纠错结果。

因此要掌握：

1. 只返回 JSON。
2. 禁止 Markdown。
3. 字段必须完整。
4. 枚举值必须限定。
5. 输出失败时要有 fallback。
6. 解析前去掉代码块。
7. 解析失败时记录 Trace。

当前项目中有大量 JSON 解析和 fallback 逻辑，例如 `parseRouteDecision`、`firstJsonObject`、`stripCodeFence` 等。

### 5.3 Chain-of-Thought 的生产用法

学习时可以了解 Chain-of-Thought，但生产项目中不要把完整思维链原样暴露给用户。

更推荐做法是：

1. 让模型输出简短 reason。
2. 把内部推理压缩成 trace thought。
3. 对用户只展示结论、依据和下一步动作。
4. 不暴露敏感 prompt。
5. 不暴露系统策略。

当前项目的 Trace 会记录 `thought`、`actionType`、`actionName`、`observation`，这比直接给用户展示完整思维链更适合生产。

## 6. 第二阶段补充：意图识别与路由

你的原路线里没有单独写“意图识别与路由”，但这是企业 Agent 的核心。

一个 WMS Agent 至少需要区分：

1. 用户是在闲聊还是问系统能力。
2. 用户是在问业务流程还是查实时数据。
3. 用户是在查数据还是要分析建议。
4. 用户是不是要执行动作。
5. 用户有没有提供足够参数。
6. 用户是否越权。

当前项目中的路由包括：

1. `general_chat`：普通问答和域外拒答。
2. `rag_chat`：规则、流程、文档说明。
3. `business_sql`：真实数据库查询。
4. `analysis_advice`：查数据后分析建议。

推荐在你的知识图谱中补充：

用户问题 -> 问题纠错 -> 意图识别 -> 路由选择 -> 进入对应链路。

并且要写清楚几个 WMS 例子：

1. “销售出库库存不足怎么办？”走 RAG，因为问处理流程。
2. “哪些销售出库库存不足？”走 business_sql，因为要查当前数据。
3. “分析一下库存不足原因并给补货建议”走 analysis_advice，因为要查数据再分析。
4. “最近一个月入库商品有哪些？”走 business_sql，因为要查数据库。
5. “入库流程怎么操作？”走 rag_chat，因为问业务流程。

## 7. 第二阶段补充：Memory 不能只保存历史消息

你已经写了 Memory，但还需要补充 Memory 的分层。

常见 Memory 分为：

1. 短期记忆：最近几轮对话。
2. 长期记忆：用户长期偏好或历史知识。
3. 摘要记忆：把长对话压缩成 summary。
4. 实体记忆：用户提到的商品、仓库、客户、供应商、单号。
5. 任务状态记忆：当前正在执行的任务进度。
6. 工具结果记忆：上一轮工具或 SQL 查询结果。

当前项目有三类：

1. `agent_conversation`：会话。
2. `agent_message`：历史消息。
3. `agent_entity_memory`：实体记忆。

其中实体记忆是非常重要的设计。比如用户第一轮问“合肥一号仓的文件夹库存”，第二轮问“那最近有入库吗”，系统需要知道“那”可能指文件夹和合肥一号仓。

但也要注意：实体记忆只能保存业务对象锚点，不能长期保存库存数量、金额、订单状态这类会变化的数据。当前项目注释里也写明了：下一轮金额、库存等事实仍然必须重新查工具或 SQL。

学习路线中建议补充：

1. 记忆不是数据库事实。
2. 会变化的业务数据不能从历史回答里复用。
3. 记忆要有窗口限制。
4. 摘要要定期更新。
5. 实体记忆要做去重和过期。
6. 上下文长度要有预算。

## 8. 第二阶段补充：ReAct 不等于无限循环调用工具

你提到 ReAct 模式，这是 Agent 的核心模式之一。

ReAct 的基本结构是：

1. Reason：思考下一步需要什么。
2. Act：调用工具。
3. Observe：读取工具返回。
4. Repeat：继续判断是否需要下一步。
5. Final：输出答案。

但生产项目中必须给 ReAct 加约束：

1. 最大轮数。
2. 每次工具调用必须有 Schema。
3. Observation 要截断。
4. 工具失败要有 fallback。
5. 重复调用同一工具要限制。
6. 执行型工具必须用户确认。
7. 每一步要写 Trace。
8. 工具权限要校验。

当前项目在配置中已有：

1. `agent.react.max-rounds`。
2. `agent.react.max-observation-chars`。
3. `AgentToolRouter` 工具描述。
4. `AgentTool` 工具 Schema。
5. `PermissionService.canCallAgentTool` 工具权限。
6. 执行型工具需要 `confirmed=true`。

学习路线里应补充一句：ReAct 是思考和工具调用框架，但企业项目必须配合权限、确认、幂等、轮数限制和 Trace，否则风险很高。

## 9. 第三阶段补充：Function Calling 要分查询型和执行型

你已经写了 Function Calling，但还需要补充工具分类。

工具一般分为两类：

1. 查询型工具：只读查询，不改变系统状态。
2. 执行型工具：创建建议、创建单据、发送通知、修改数据。

当前项目里大部分工具是查询型，例如：

1. `inventory_query`。
2. `customer_query`。
3. `supplier_query`。
4. `sales_order_query`。
5. `stock_in_query`。
6. `stock_out_query`。
7. `inventory_flow_query`。
8. `replenishment_advice`。
9. `transfer_advice`。

也有执行型工具：

1. `create_replenishment_suggestion`。
2. `create_transfer_suggestion`。

执行型工具需要特别控制：

1. 必须用户明确确认。
2. 参数必须完整。
3. 要做权限校验。
4. 要有幂等 key。
5. 最好先生成草稿，不直接写最终业务单据。
6. 执行结果要写 Trace。
7. 失败要返回可解释错误。

这部分是你当前学习图谱里缺的。Function Calling 不是“模型能调 Java 方法”这么简单，关键是工具治理。

## 10. 第三阶段补充：工具注册表与工具 Schema

一个可维护的 Agent 项目不应该把工具写死在 prompt 字符串里。

应该有：

1. 工具接口。
2. 工具名称。
3. 工具分类。
4. 工具说明。
5. 参数 Schema。
6. 返回格式。
7. 权限需求。
8. 是否执行型。
9. 排序。
10. 是否启用。

当前项目中：

1. `AgentTool` 定义工具接口。
2. `AgentToolSchema` 定义工具 Schema。
3. `AgentToolParameter` 定义参数。
4. `AgentToolRouter` 汇总工具列表。
5. `AgentToolSupport` 提供公共能力。
6. `AgentToolResult` 表示工具结果。

建议你的学习文档中增加：

工具注册 -> 工具 Schema -> LLM 选择工具 -> 参数解析 -> 权限校验 -> 执行工具 -> Observation -> 最终回答。

## 11. 第三阶段补充：业务权限与 Agent 工具权限

企业 Agent 不能绕过系统权限。

普通用户不能因为用了 AI 就查到自己无权访问的数据。工具调用也必须跟页面权限一致。

当前项目中 `PermissionService` 已经把 Agent 工具映射到页面权限：

1. `inventory_query` 需要 inventory view。
2. `customer_query` 需要 customer view。
3. `supplier_query` 需要 supplier view。
4. `sales_order_query` 需要 sales view。
5. `stock_in_query` 需要 stockInApproval view。
6. `stock_out_query` 需要 stockOutApproval view。
7. `create_replenishment_suggestion` 需要 purchase add。
8. `create_transfer_suggestion` 需要 inventoryTransfer add。

因此学习图谱里必须补一块：

Agent 权限 = HTTP 权限 + 工具权限 + 数据范围权限 + 执行动作确认。

## 12. RAG 补充：离线索引和在线检索要分开

你已经写了 RAG 构建索引和检索生成，这是正确的。但要明确分为两个流程。

离线索引流程：

1. 上传文档。
2. 校验格式和大小。
3. Reader 读取文本。
4. Cleaner 清洗文本。
5. Chunker 切片。
6. 写父切片。
7. 写子切片。
8. 子切片向量化。
9. 写向量库。
10. 写关键词索引。
11. 记录文档状态。

在线检索流程：

1. 用户问题改写。
2. 关键词检索。
3. 向量检索。
4. 结果融合。
5. rerank 重排。
6. 父切片回填。
7. 低质量过滤。
8. 组装 prompt。
9. 调用模型回答。
10. 写 Trace。

当前项目刚好是这样实现的：

1. 离线索引：`RagIngestionService`。
2. 文档读取：`DocumentReader` 和 `TextDocumentReader`。
3. 清洗：`DocumentCleaner` 和 `TextEncodingSanitizer`。
4. 父子切片：`ParentChildChunker`。
5. 关键词索引：`AgentIndexService.indexChildChunk` 写 Elasticsearch。
6. 向量索引：`OllamaEmbeddingService` + `AgentIndexService.storeEmbedding` 写 PGvector。
7. 在线检索：`AgentChatService.retrieveWithStatus`。
8. 重排：`RagRerankService`。
9. 父切片回填：`RagParentChunkMapper`。

## 13. RAG 补充：切片策略不只是固定大小

你已经列了 Fixed Size、Recursive、Document Based、Semantic、LLM-based、父子分片。

建议补充各自适用场景：

固定大小分块适合快速实现，但容易切断语义。

递归分块适合普通 Markdown、TXT、说明文档，优先按标题、段落、句子切。

基于文档结构分块适合 Markdown、HTML、PDF 章节、Word 标题。

语义分块适合长文本知识库，需要 embedding 或语义边界判断。

LLM-based Chunking 成本高，适合高价值文档，不适合大量实时导入。

父子分片适合企业知识库。子分片用于精确召回，父分片用于补充上下文，避免回答时只拿到碎片。

当前项目采用父子分片，属于比较适合业务文档和数据库说明文档的方案。

## 14. RAG 补充：元数据很重要

RAG 不应该只存文本和向量，还应该存元数据。

常见元数据包括：

1. documentId。
2. parentChunkId。
3. fileName。
4. fileType。
5. title。
6. docCategory。
7. businessModule。
8. relatedTables。
9. keywords。
10. createTime。
11. version。
12. owner。
13. permissionScope。

当前项目在 `RagIngestionService.buildChildChunk` 中已经写入：

1. documentId。
2. parentChunkId。
3. fileName。
4. fileType。
5. title。
6. docCategory。
7. businessModule。
8. relatedTables。
9. keywords。
10. createTime。

后续可以补充：

1. 文档版本。
2. 文档状态。
3. 权限范围。
4. 是否可用于 SQL schema。
5. 是否可用于普通业务流程问答。

## 15. RAG 补充：混合检索、融合和重排

只做向量检索并不够。企业业务系统有大量编码、单号、SKU、字段名、表名、状态枚举，这些内容向量检索不一定稳定。

更可靠的方案是混合检索：

1. 关键词检索适合 SKU、单号、字段名、表名、精确短语。
2. 向量检索适合语义相近的问题。
3. RRF 融合用于合并多个检索列表。
4. rerank 用于最终排序。

当前项目已经有：

1. Elasticsearch 关键词检索。
2. PGvector 向量检索。
3. RRF 融合。
4. BGE-Reranker 重排。

这是你学习图谱中应该明确写出的高级 RAG 能力。

## 16. RAG 补充：知识库质量控制

RAG 效果不只是模型问题，更多取决于知识库质量。

需要补充：

1. 文档编码检测。
2. 乱码修复。
3. HTML 噪声清理。
4. 重复段落清理。
5. 空片段过滤。
6. 低质量片段过滤。
7. 文档导入失败状态。
8. 索引幂等。
9. 文档删除和索引删除。
10. 文档更新和版本管理。

当前项目已有：

1. `TextEncodingSanitizer`。
2. `DocumentCleaner`。
3. 文档状态 PROCESSING、DONE、FAILED。
4. SHA-256 文件指纹。
5. Redisson 防重复导入锁。

后续可以补：

1. 同一文档重新上传时的版本管理。
2. 删除文档时同步删除 ES 和 PGvector。
3. 知识库片段质量评分。
4. 文档命中率统计。

## 17. RAG 补充：维度一致性和批量 Embedding

你已经提到维度一致性，这是非常关键的。

需要进一步补充：

1. 同一个向量表只能存同一维度的 embedding。
2. 切换 embedding 模型时通常要重建索引。
3. embedding_model 应写入向量表。
4. content_hash 可用于判断是否需要重新向量化。
5. 大批量导入时不要一条一条同步 embed。
6. 可以使用批量 embedding 或异步队列。
7. 导入失败要可重试。

当前项目的 `AgentIndexService.storeEmbedding` 已写入：

1. embedding。
2. embedding_model。
3. content_hash。
4. metadata。

当前 `OllamaEmbeddingService` 对长文本会分块后求平均向量，但整体仍偏同步。后续如果文档量大，可以改成异步任务或批量 embedding。

## 18. 第三阶段必须补充：text-to-SQL

你的原路线里重点写了 RAG 和 Function Calling，但结合你的项目，必须单独补一章 text-to-SQL。

因为 WMS 用户大量问题不是问文档，而是问业务数据库：

1. 最近一个月有哪些入库商品？
2. 某商品库存还有多少？
3. 哪些商品低于安全库存？
4. 哪些销售单还没有出库？
5. 哪些商品锁定库存过高？
6. 最近采购金额最高的供应商是谁？

这些问题不能靠 RAG 文档回答，必须查数据库。

标准流程是：

用户问题 -> 意图识别 -> 业务口径规划 -> Schema/业务词典检索 -> SQL 生成 -> SQL 校验 -> 只读执行 -> 结果解释 -> Trace 记录。

当前项目已经实现了这个主链路：

1. 路由：`AgentChatService` 判断 business_sql。
2. 问题改写：`QueryRewriteService`。
3. Schema 上下文：RAG schema 片段 + `SqlExecutorService.buildStructuredSchemaContext`。
4. 业务口径：business_sql plan 和 semantic policy。
5. SQL 生成：LLM。
6. SQL 安全：`SqlExecutorService.normalizeSelectSql`。
7. Schema 校验：information_schema 校验表、字段、别名。
8. 执行前检查：EXPLAIN。
9. 只读执行：JdbcTemplate。
10. 结果解释：LLM。
11. Trace：`AgentTraceService`。

所以你的知识图谱中必须把 text-to-SQL 从 RAG 里拆出来，作为独立能力。

## 19. text-to-SQL 补充：业务口径比 SQL 语法更重要

WMS text-to-SQL 最大难点不是写 SELECT，而是判断用户到底要什么口径。

例如“商品数量”可能表示：

1. 当前库存数量。
2. 可用库存数量。
3. 锁定库存数量。
4. 入库数量。
5. 出库数量。
6. 采购数量。
7. 销售数量。
8. 调拨数量。
9. 盘点差异数量。

“最近一个月入库商品数量”应该查入库明细或库存流水，而不是查当前库存。

“库存不足”应该比较可用库存和安全库存，而不是只看 stock_num。

“销售未出库”应该看销售单出库状态或关联出库单状态。

因此 text-to-SQL 必须有业务口径规划：

1. 识别业务对象。
2. 识别时间范围。
3. 识别指标。
4. 识别维度。
5. 识别状态枚举。
6. 识别默认排序。
7. 识别默认 LIMIT。
8. 识别需要解释的字段。

当前项目已经开始做 semantic policy，这是正确方向。后续建议将业务口径沉淀成可维护文档或配置。

## 20. text-to-SQL 补充：SQL 安全网

text-to-SQL 不能让模型生成 SQL 后直接执行。

必须补充安全网：

1. 只允许 SELECT。
2. 禁止多语句。
3. 禁止注释。
4. 禁止占位符残留。
5. 禁止 SELECT *。
6. 禁止危险函数。
7. 禁止 FOR UPDATE。
8. 强制 LIMIT。
9. 校验表存在。
10. 校验字段存在。
11. 校验别名存在。
12. 校验字段属于对应表。
13. 校验未限定字段是否歧义。
14. EXPLAIN 检查可执行性。
15. 捕获错误并让模型修复。

当前项目中 `SqlExecutorService` 已经覆盖了大部分安全要求。这是你学习图谱里非常重要的一块。

## 21. 固定 SQL 场景 Agent

你原路线主要关注动态 Agent，但你的项目里还有固定 SQL 场景，这是 WMS 项目非常实用的形态。

固定 SQL 场景指：

1. 后端写死或封装好查询。
2. 查询结果由后端保证准确。
3. LLM 只负责总结、解释、生成建议。
4. LLM 不决定底层 SQL。

当前项目中的固定场景包括：

1. AI 库存分析。
2. AI 报表总结。
3. AI 补货建议。
4. AI 出库风险提示。
5. AI 异常提醒。

这类场景的优势是：

1. 稳定。
2. 可控。
3. 容易做权限。
4. 容易做页面展示。
5. 不容易出现 SQL 乱写。
6. 适合高频业务页面。

缺点是：

1. 灵活性不如动态 text-to-SQL。
2. 每个场景都要后端开发。
3. 覆盖范围取决于固定 SQL 设计。

学习图谱中建议增加：

动态 Agent 适合开放式查询，固定 SQL Agent 适合高频核心场景。两者应该同时存在。

## 22. Agent 输出不应只有 answer

很多初学项目只返回一段文字，但企业 Agent 应该返回结构化结果。

建议输出包括：

1. answer：自然语言回答。
2. intent：识别到的意图。
3. route：执行路线。
4. sql：如果走 business_sql，返回执行 SQL。
5. rows：必要时返回结构化数据。
6. recommendedActions：推荐动作。
7. actionPlan：动作计划。
8. traceId：追踪编号。
9. warnings：降级或数据不足提示。
10. sources：RAG 引用片段。

当前项目固定场景已经返回：

1. policy。
2. sceneTools。
3. recommendedActions。
4. actions。
5. actionPlan。

这是一个很好的方向。后续可以让普通聊天、RAG 和 business_sql 也统一返回更多结构化元数据。

## 23. 第四阶段补充：Trace 不只是日志

你已经写了可观测性与 Agent Trace，但需要展开。

Trace 应该回答这些问题：

1. 用户原始问题是什么？
2. 修正后问题是什么？
3. 走了哪条路线？
4. 为什么走这条路线？
5. 检索了哪些文档？
6. 命中了哪些 chunk？
7. 调用了哪些工具？
8. 生成了什么 SQL？
9. SQL 校验是否通过？
10. SQL 查出多少行？
11. 最终回答是什么？
12. 哪一步失败？
13. 耗时是多少？
14. 使用了哪个模型？

当前项目的 `AgentTraceService` 已经记录：

1. `agent_trace`。
2. `agent_trace_step`。
3. route。
4. intent。
5. actionType。
6. actionName。
7. actionArguments。
8. observation。
9. sqlText。
10. dataJson。
11. rowCount。
12. success。
13. errorMessage。
14. durationMs。

后续可以补：

1. token 数量。
2. 模型耗时。
3. 检索耗时。
4. SQL 执行耗时。
5. 用户反馈。
6. trace replay。
7. trace diff。

## 24. 第四阶段补充：评测集

没有评测集，Agent 优化只能靠感觉。

建议建立 WMS Agent 评测集，至少覆盖：

1. 普通聊天是否拒答域外问题。
2. 流程问题是否走 RAG。
3. 数据查询是否走 business_sql。
4. 分析建议是否走 analysis_advice。
5. 入库数量问题是否查入库明细。
6. 当前库存问题是否查 inventory。
7. 可用库存是否扣除 locked_num。
8. 低库存是否比较 safe_stock。
9. 销售未出库是否看出库状态。
10. SQL 是否只读。
11. SQL 是否不使用 SELECT *。
12. 没查到数据时是否诚实说明。
13. RAG 未命中时是否提示补充资料。

每条评测用例建议包含：

1. question。
2. expectedRoute。
3. expectedTables。
4. expectedMetrics。
5. forbiddenBehavior。
6. expectedAnswerKeywords。
7. expectedSqlPattern。

你的项目已有 Trace，后续可以把线上 Trace 中的问题沉淀成评测集。

## 25. 第四阶段补充：用户反馈闭环

真正可优化的 Agent 需要用户反馈。

建议增加：

1. 点赞。
2. 点踩。
3. 错误类型。
4. 正确答案备注。
5. 是否 SQL 错误。
6. 是否口径错误。
7. 是否文档缺失。
8. 是否权限问题。

反馈可以反向优化：

1. prompt。
2. schema 文档。
3. SQL 示例。
4. 业务词典。
5. 工具描述。
6. 路由规则。
7. RAG 文档。

当前项目有 Trace，但还没有明显的反馈表和反馈接口。建议后续补充 `agent_feedback`。

## 26. 还应新增第五阶段：安全与治理

你的路线目前停在 Trace，但生产 Agent 还需要安全与治理。

安全治理包括：

1. 认证。
2. 权限。
3. 数据范围。
4. 敏感字段脱敏。
5. SQL 只读。
6. 工具确认。
7. 操作审计。
8. Prompt 注入防护。
9. RAG 文档权限。
10. 业务动作审批。

当前项目已经有：

1. JWT。
2. RBAC。
3. HTTP 权限映射。
4. Agent 工具权限映射。
5. SQL 只读执行。
6. 执行型工具 confirmed=true。
7. Trace。

后续建议补：

1. Prompt 注入检测。
2. RAG 文档权限隔离。
3. 敏感字段屏蔽。
4. 高风险动作二次确认。
5. SQL 表级白名单或黑名单。
6. 用户数据范围过滤。

## 27. 还应新增第六阶段：工程化与性能

Agent 项目上线后会遇到性能问题。

需要补充：

1. 模型调用超时。
2. RAG 检索超时。
3. rerank 超时。
4. SQL 查询超时。
5. 缓存。
6. 限流。
7. 并发控制。
8. 异步任务。
9. 文档导入队列。
10. 模型不可用降级。
11. 大结果集分页。
12. Token 成本控制。

当前项目已有：

1. RestTemplate 超时配置。
2. RAG 检索数量限制。
3. prompt chunk 字符限制。
4. SQL LIMIT。
5. Redisson 分布式锁。
6. RAG 导入文件大小限制。
7. 低质量文本过滤。

后续可以补：

1. 文档导入异步化。
2. Embedding 批量化。
3. RAG 检索缓存。
4. business_sql 结果缓存。
5. 模型调用熔断。
6. 管理端查看模型健康状态。

## 28. 还应新增第七阶段：从 Agent 到业务闭环

很多 Agent 项目只停留在“回答问题”。企业项目更重要的是业务闭环。

WMS Agent 的闭环可以是：

1. 发现库存不足。
2. 查找缺口商品。
3. 查询可调拨仓库。
4. 生成调拨建议。
5. 用户确认。
6. 创建调拨申请或建议通知。
7. 仓库处理。
8. 回写业务状态。
9. 后续跟踪 Trace。

当前项目已经开始做：

1. 补货建议。
2. 调拨建议。
3. 销售库存风险。
4. recommendedActions。
5. actionPlan。

后续可以进一步做：

1. 建议草稿表。
2. 人工确认页面。
3. Agent 生成单据草稿。
4. 审批流。
5. 执行结果追踪。
6. 失败重试。

这部分才是真正从 AI 助手走向业务 Agent 的关键。

## 29. 建议你最终整理出的完整学习图谱

建议把 Java Agent 学习路线整理成以下结构。

第一阶段：模型框架与基础调用。

1. Spring AI、Spring Alibaba、LangChain4j 的定位。
2. ChatModel、ChatClient、EmbeddingModel、VectorStore 的边界。
3. 模型配置、超时、流式、非流式。
4. 自研模型接入层和框架接入层的区别。

第二阶段：Prompt 和对话基础。

1. System Prompt、User Prompt、Assistant。
2. Few-Shot。
3. 结构化 JSON 输出。
4. Prompt 分类。
5. Prompt 版本管理。
6. 输出解析和 fallback。

第三阶段：Agent 路由、记忆和 ReAct。

1. 问题纠错。
2. 意图识别。
3. 路由分发。
4. 短期记忆。
5. 摘要记忆。
6. 实体记忆。
7. 上下文预算。
8. ReAct 轮次控制。
9. Observation 裁剪。

第四阶段：工具调用与 Function Calling。

1. 工具接口。
2. 工具 Schema。
3. 查询型工具。
4. 执行型工具。
5. 工具权限。
6. 用户确认。
7. 幂等。
8. 工具结果解释。

第五阶段：RAG。

1. 文档读取。
2. 文本清洗。
3. 切片策略。
4. 父子分片。
5. Embedding。
6. VectorStore。
7. 关键词检索。
8. 向量检索。
9. RRF 融合。
10. rerank。
11. Prompt 组装。
12. RAG 未命中处理。
13. 文档版本和权限。

第六阶段：text-to-SQL。

1. 业务数据问题识别。
2. 业务口径规划。
3. Schema 检索。
4. 业务词典。
5. SQL 生成。
6. SQL 安全校验。
7. EXPLAIN。
8. 只读执行。
9. 结果解释。
10. SQL Trace。
11. SQL 评测集。

第七阶段：固定场景 Agent。

1. 固定 SQL 场景。
2. 后端确定性查询。
3. LLM 总结。
4. recommendedActions。
5. actionPlan。
6. 本地 fallback summary。
7. 页面交互闭环。

第八阶段：可观测性与评测。

1. Agent Trace。
2. Trace Step。
3. 日志。
4. 指标。
5. 评测集。
6. 用户反馈。
7. Trace 回放。
8. Prompt 和 SQL 优化闭环。

第九阶段：安全治理和生产化。

1. JWT。
2. RBAC。
3. 工具权限。
4. 数据范围。
5. 敏感字段。
6. Prompt 注入。
7. 限流。
8. 熔断。
9. 缓存。
10. 异步任务。
11. 成本控制。

## 30. 当前项目已完成和待补充对照表

模型调用：已完成基础封装。当前有 `OllamaService`，但缺少多模型供应商统一抽象。

流式输出：已完成。当前通过 `Flux<String>` 和 Ollama streaming 实现。

Prompt：已完成多个业务 prompt。后续可补 prompt 外置和版本管理。

意图路由：已完成。当前有 general_chat、rag_chat、business_sql、analysis_advice。

Memory：已完成基础会话、消息、实体记忆。后续可补记忆过期、摘要自动更新策略、工具结果引用策略。

ReAct：已有工具 Schema 和工具调用基础。后续可进一步规范 ReAct loop 和工具执行日志。

Function Calling：已有自定义工具接口和工具路由。后续可补标准函数调用格式、工具启停配置、执行型工具幂等。

RAG 文档入库：已完成 TXT 类文档基础导入和父子切片。后续可补 PDF、Word、Markdown、HTML reader。

RAG 检索：已完成 ES + PGvector + RRF + rerank + 父切片回填。后续可补文档权限、版本、删除同步。

Embedding：已完成基础调用。后续可补批量 embedding 和异步导入。

VectorStore：已自研 PGvector 写入和检索。后续可考虑统一 VectorStore 接口。

text-to-SQL：已完成主链路。后续可补评测集、反馈闭环、业务词典配置化。

SQL 安全：已完成较多校验。后续可补表级白名单、字段脱敏、查询超时。

固定 SQL 场景：已完成多个 WMS 场景。后续可补场景配置化、动作草稿表。

Trace：已完成。后续可补 token、成本、模型耗时、trace replay。

反馈闭环：待补充。建议新增 `agent_feedback`。

生产治理：部分完成。后续重点是限流、熔断、缓存、模型健康检查、RAG 权限。

## 31. 推荐你下一步学习和改造顺序

第一步，先把 Agent 路由理解透。明确什么问题走 RAG，什么问题走 business_sql，什么问题走 analysis_advice。

第二步，把 Memory 分层理解透。尤其要记住：业务事实不能长期记忆，库存和金额每次都要重新查。

第三步，深入理解 RAG 离线索引和在线检索的区别。当前项目是父子切片、ES、PGvector、rerank 的组合，已经超过入门 RAG。

第四步，重点学习 text-to-SQL。你的 WMS 项目里 text-to-SQL 比普通 RAG 更关键，因为用户最常问的是实时业务数据。

第五步，补 Agent 评测集。没有评测集，就无法判断 prompt、RAG、SQL 是否真的变好了。

第六步，补反馈闭环。让用户能标注“回答错了、SQL 错了、口径错了、文档缺失”。

第七步，再考虑接入 Spring AI 或 LangChain4j。框架能提升开发效率，但不能替代业务口径、权限、安全和评测。

## 32. 最重要的结论

Java Agent 学习不能只学框架 API。框架只能解决模型调用、工具调用、向量库接入的一部分问题。

真正的企业级 Agent 项目，还必须解决：

1. 用户问题怎么分流。
2. 哪些问题查知识库。
3. 哪些问题查数据库。
4. 查数据库时口径怎么定。
5. SQL 怎么保证安全。
6. 工具怎么保证权限。
7. 执行动作怎么确认。
8. 回答错了怎么追踪。
9. 文档缺了怎么发现。
10. 系统上线后怎么评测和优化。

结合当前 WMS 项目，你的学习图谱应该从“框架 + Prompt + RAG + Function Calling”升级为“路由 + 记忆 + 工具 + RAG + text-to-SQL + 固定场景 + Trace + 评测 + 安全治理”的完整工程图谱。

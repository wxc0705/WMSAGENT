---
docCategory: 数据库说明
businessModule: agent_rag
relatedTables:
  - agent_conversation
  - agent_message
  - agent_entity_memory
  - agent_trace
  - agent_trace_step
  - rag_document
  - rag_parent_chunk
  - biz_notification
  - chat_history
keywords:
  - Agent
  - RAG
  - 对话
  - trace
  - SQL追踪
  - 实体记忆
  - 文档入库
  - 通知
---

# Agent、RAG 与通知日志 Schema 文档

这些表用于追踪智能问答、RAG 文档、实体记忆、业务通知和历史消息。业务 SQL 路由通常不会查询这些表，除非用户明确询问 Agent 运行情况、文档入库情况、通知或聊天历史。

## 1. `agent_conversation` 会话表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `id` | 会话ID | 与消息、实体记忆关联 |
| `user_id` | 用户ID | 关联业务用户 |
| `title` | 会话标题 | 展示会话列表 |
| `summary` | 会话摘要 | 长对话摘要 |
| `create_time` | 创建时间 | 会话开始时间 |
| `update_time` | 更新时间 | 会话最近更新时间 |

常见问题：某用户最近的会话、某会话摘要、会话数量统计。

## 2. `agent_message` 消息表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `conversation_id` | 会话ID | 关联 `agent_conversation.id` |
| `user_id` | 用户ID | 消息所属用户 |
| `role` | 角色 | 用户或助手 |
| `message_type` | 消息类型 | 文本、工具、系统等 |
| `content` | 内容 | 消息正文 |
| `create_time` | 创建时间 | 消息时间排序 |

查询会话消息时按 `conversation_id` 和 `create_time` 排序。

## 3. `agent_entity_memory` 实体记忆表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `conversation_id` | 会话ID | 同一会话内实体记忆 |
| `user_id` | 用户ID | 用户维度查询 |
| `entity_type` | 实体类型 | product、warehouse、customer 等 |
| `entity_key` | 实体键 | 通常为实体ID或唯一编码 |
| `entity_name` | 实体名称 | 展示和指代消解 |
| `source_intent` | 来源意图 | 记录来自哪个意图 |
| `metadata_json` | 元数据JSON | 额外实体信息 |
| `last_mention_time` | 最近提及时间 | 指代消解排序 |

实体记忆用于处理“这个仓库”“刚才那个商品”等指代。

## 4. `agent_trace` 问答追踪表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `conversation_id` | 会话ID | 可为空 |
| `user_id` | 用户ID | 用户维度 |
| `role` | 用户角色 | 权限或上下文 |
| `original_question` | 原始问题 | 用户输入 |
| `corrected_question` | 改写后问题 | 查询改写结果 |
| `route` | 路由 | 如 `ROUTE_BUSINESS_SQL` |
| `intent` | 意图 | 系统识别意图 |
| `answer` | 答案 | 最终回答 |
| `success` | 是否成功 | 1成功 0失败 |
| `error_message` | 错误信息 | 排查失败原因 |
| `model_name` | 模型名称 | 使用的 LLM |
| `start_time` | 开始时间 | 耗时统计 |
| `end_time` | 结束时间 | 耗时统计 |
| `duration_ms` | 耗时毫秒 | 性能分析 |

常见问题：最近失败的问题、某路由成功率、业务 SQL 耗时、某次问答生成了什么答案。

## 5. `agent_trace_step` 追踪步骤表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `trace_id` | trace ID | 关联 `agent_trace.id` |
| `step_no` | 步骤编号 | 按步骤排序 |
| `step_type` | 步骤类型 | query_rewrite、rag_retrieve、sql_generate 等 |
| `thought` | 思考摘要 | 内部过程摘要 |
| `action_type` | 动作类型 | tool、model、sql 等 |
| `action_name` | 动作名称 | 工具或服务名 |
| `action_arguments` | 动作参数 | 输入参数 |
| `observation` | 观察结果 | 工具结果摘要 |
| `sql_text` | SQL文本 | 生成或执行的 SQL |
| `data_json` | 数据JSON | 查询结果 |
| `row_count` | 行数 | SQL 结果行数 |
| `success` | 是否成功 | 步骤成功标记 |
| `error_message` | 错误信息 | 步骤错误 |
| `duration_ms` | 耗时毫秒 | 步骤性能 |

排查业务 SQL 时重点查看 `step_type`, `sql_text`, `observation`, `error_message`。

## 6. `rag_document` 文档表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `file_name` | 文件名 | 文档来源，当前 docCategory 可由文件名推断 |
| `file_type` | 文件类型 | Markdown、PDF、TXT 等 |
| `file_size` | 文件大小 | 文档大小 |
| `sha256` | 文件哈希 | 去重 |
| `status` | 状态 | 入库状态 |
| `error_message` | 错误信息 | 入库失败原因 |
| `parent_chunk_count` | 父 chunk 数 | 文档分块统计 |
| `child_chunk_count` | 子 chunk 数 | 文档分块统计 |
| `create_user` | 创建人 | 上传用户 |

## 7. `rag_parent_chunk` 父 chunk 表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `document_id` | 文档ID | 关联 `rag_document.id` |
| `chunk_no` | chunk 编号 | 文档内序号 |
| `title` | 标题 | 检索展示 |
| `content` | 内容 | 父 chunk 文本 |
| `token_estimate` | token 估算 | 控制上下文长度 |

当前项目的文档 metadata 通常在入库子 chunk 时生成，字段包括 `documentId`, `parentChunkId`, `fileName`, `fileType`, `docCategory`, `businessModule`, `relatedTables`, `keywords` 等。

## 8. `biz_notification` 业务通知表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `message_key` | 幂等消息键 | 去重 |
| `biz_type` | 业务类型 | `STOCK_IN/STOCK_OUT/PURCHASE/SALES/TRANSFER` |
| `biz_id` | 业务单ID | 关联具体业务单 |
| `biz_no` | 业务单号 | 展示和过滤 |
| `title` | 通知标题 | 展示 |
| `content` | 通知内容 | 展示 |
| `level` | 通知级别 | success、warning、error 等 |
| `route` | 前端跳转地址 | 展示或跳转 |
| `target_role` | 目标角色 | 按角色通知 |
| `target_user_id` | 目标用户 | 关联 `user.id` |
| `is_read` | 是否已读 | 0未读 1已读 |
| `read_time` | 读取时间 | 阅读统计 |

## 9. `chat_history` 聊天记录表

| 字段 | 中文含义 | SQL 使用建议 |
| --- | --- | --- |
| `user_id` | 用户ID | 关联 `user.id` |
| `role` | 角色 | user 或 assistant |
| `content` | 内容 | 聊天内容 |
| `create_time` | 创建时间 | 消息时间 |

该表与 `agent_message` 有重叠，优先使用 `agent_conversation` 和 `agent_message` 查询 Agent 会话。

## 10. 查询注意事项

1. 用户问业务数据时优先查 WMS 业务表，不要误查 Agent 日志表。
2. 用户问“刚才问了什么”“为什么失败”“生成了什么 SQL”时使用 `agent_trace` 和 `agent_trace_step`。
3. 用户问“文档是否入库”“文档 chunk 数”时使用 `rag_document` 和 `rag_parent_chunk`。
4. 用户问“未读通知”“某角色通知”时使用 `biz_notification`。

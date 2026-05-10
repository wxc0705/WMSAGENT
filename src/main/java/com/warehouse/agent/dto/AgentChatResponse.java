package com.warehouse.agent.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class AgentChatResponse {
    private Long conversationId; // 当前回答所属的会话 ID
    private String answer; // 返回给用户的最终回答
    private String intent; // 本轮回答类型或意图标识
    private String sql; // ReAct 分支最终执行的只读 SQL
    private Integer rowCount = 0; // 工具或 SQL 返回的数据行数
    private Object data; // 工具调用或 SQL 查询得到的原始业务数据
    private QueryRewriteResult rewrite; // RAG 或分析场景的问题改写结果
    private List<RetrievedChunk> retrievedChunks = new ArrayList<>(); // RAG 检索命中的知识片段
}

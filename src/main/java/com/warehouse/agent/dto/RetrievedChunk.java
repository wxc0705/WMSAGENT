package com.warehouse.agent.dto;

import lombok.Data;

import java.util.List;

@Data
public class RetrievedChunk {
    private String childChunkId; // 子切片在检索索引中的 ID
    private Long documentId; // 所属知识库文档 ID
    private Long parentChunkId; // 所属父切片 ID，用于回表补充上下文
    private String fileName; // 来源文件名
    private String title; // 片段标题或章节标题
    private String text; // 命中的片段文本内容
    private String source; // 检索来源，例如 Elasticsearch 或 PGVector
    private Double score; // 原始检索得分
    private Double rerankScore; // 重排序后的综合得分
    private String rerankReason; // 重排序命中理由或解释
    private String fileType; // 文档类型
    private String businessModule; // 业务模块
    private String docCategory; // 文档分类，例如 schema/sql_example/process
    private List<String> relatedTables; // 相关表
    private List<String> keywords; // 关键词
}

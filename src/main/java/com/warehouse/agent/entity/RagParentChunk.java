package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RagParentChunk {
    private Long id; // 父切片主键 ID
    private Long documentId; // 所属 RAG 文档 ID
    private Integer chunkNo; // 父切片在文档中的顺序号
    private String title; // 父切片标题或章节名
    private String content; // 父切片完整文本内容
    private Integer tokenEstimate; // 父切片预估 token 数
    private LocalDateTime createTime; // 父切片创建时间
}

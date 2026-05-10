package com.warehouse.agent.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RagDocument {
    private Long id; // RAG 文档主键 ID
    private String fileName; // 文档文件名
    private String fileType; // 文档类型或扩展名
    private Long fileSize; // 文档大小，单位字节
    private String sha256; // 文件内容 SHA-256 摘要，用于去重
    private String status; // 文档入库处理状态
    private String errorMessage; // 文档处理失败时的错误信息
    private Integer parentChunkCount; // 父切片数量
    private Integer childChunkCount; // 子切片数量
    private Long createUser; // 上传文档的用户 ID
    private LocalDateTime createTime; // 文档记录创建时间
    private LocalDateTime updateTime; // 文档记录更新时间
}

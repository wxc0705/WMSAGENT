package com.warehouse.agent.dto;

import lombok.Data;

@Data
public class AgentDocumentUploadResponse {
    private Long documentId; // 入库后的知识库文档 ID
    private String fileName; // 上传文件名
    private String status; // 文档处理状态
    private Integer parentChunkCount; // 生成的父切片数量
    private Integer childChunkCount; // 生成的子切片数量
    private Long fileSize; // 上传文件大小，单位字节
}

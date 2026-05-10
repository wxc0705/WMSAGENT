package com.warehouse.agent.index;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;

@Data
public class EsDocumentChunk {
    private String indexName;
    private String childChunkId;
    private Long documentId;
    private Long parentChunkId;
    private Integer parentChunkNo;
    private Integer childChunkNo;
    private String fileName;
    private String title;
    private String text;
    private Map<String, Object> metadata = new HashMap<>();
}

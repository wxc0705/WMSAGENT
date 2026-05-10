package com.warehouse.agent.service;

import com.warehouse.agent.AgentConstants;
import com.warehouse.agent.document.ChildChunkDraft;
import com.warehouse.agent.document.DocumentCleaner;
import com.warehouse.agent.document.DocumentReader;
import com.warehouse.agent.document.ParentChildChunker;
import com.warehouse.agent.document.ParentChunkDraft;
import com.warehouse.agent.index.AgentIndexService;
import com.warehouse.agent.index.EsDocumentChunk;
import com.warehouse.agent.index.OllamaEmbeddingService;
import com.warehouse.agent.util.TextEncodingSanitizer;
import com.warehouse.common.BusinessException;
import com.warehouse.agent.dto.AgentDocumentUploadResponse;
import com.warehouse.agent.entity.RagDocument;
import com.warehouse.agent.entity.RagParentChunk;
import com.warehouse.agent.mapper.RagDocumentMapper;
import com.warehouse.agent.mapper.RagParentChunkMapper;
import org.slf4j.Logger;
import com.warehouse.service.RedissonLockService;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Service
public class RagIngestionService {

    private static final Logger log = LoggerFactory.getLogger(RagIngestionService.class);

    private final List<DocumentReader> readers;
    private final DocumentCleaner cleaner;
    private final ParentChildChunker chunker;
    private final RagDocumentMapper documentMapper;
    private final RagParentChunkMapper parentChunkMapper;
    private final AgentIndexService indexService;
    private final OllamaEmbeddingService embeddingService;
    private final RedissonLockService redissonLockService;

    @Value("${agent.elasticsearch.index-name}")
    private String elasticsearchIndexName;

    @Value("${agent.upload.max-file-size-bytes}")
    private long maxFileSizeBytes;

    @Value("#{'${agent.upload.allowed-extensions}'.split(',')}")
    private List<String> allowedExtensions;

    public RagIngestionService(List<DocumentReader> readers,
                               DocumentCleaner cleaner,
                               ParentChildChunker chunker,
                               RagDocumentMapper documentMapper,
                               RagParentChunkMapper parentChunkMapper,
                               AgentIndexService indexService,
                               OllamaEmbeddingService embeddingService,
                               RedissonLockService redissonLockService) {
        this.readers = readers;
        this.cleaner = cleaner;
        this.chunker = chunker;
        this.documentMapper = documentMapper;
        this.parentChunkMapper = parentChunkMapper;
        this.indexService = indexService;
        this.embeddingService = embeddingService;
        this.redissonLockService = redissonLockService;
    }

    public AgentDocumentUploadResponse ingest(MultipartFile file, Long userId) {
        // 验证上传文件
        validateUpload(file);

        String fileName = TextEncodingSanitizer.repairIfMojibake(sanitizeFileName(file.getOriginalFilename()));
        byte[] bytes = readBytes(file);
        String fileHash = sha256(bytes);
        return redissonLockService.execute(
                buildDocumentIngestLockKey(fileHash),
                () -> ingestLocked(file, userId, fileName, bytes, fileHash)
        );
    }

    private AgentDocumentUploadResponse ingestLocked(MultipartFile file,
                                                     Long userId,
                                                     String fileName,
                                                     byte[] bytes,
                                                     String fileHash) {
        RagDocument document = new RagDocument();
        document.setFileName(fileName);
        document.setFileType(fileType(fileName));
        document.setFileSize((long) bytes.length);
        document.setSha256(fileHash);
        document.setStatus(AgentConstants.DOCUMENT_STATUS_PROCESSING);
        document.setCreateUser(userId);
        document.setParentChunkCount(0);
        document.setChildChunkCount(0);
        documentMapper.insert(document);

        try {
            DocumentReader reader = findReader(file);
            String rawText = TextEncodingSanitizer.repairIfMojibake(reader.read(file));
            String cleanText = TextEncodingSanitizer.cleanForRagContext(cleaner.clean(rawText, document.getFileType()));
            if (TextEncodingSanitizer.isLowQualityRagText(cleanText)) {
                throw new BusinessException("文档文本清洗后仍疑似乱码或 HTML 噪声过多，请确认文件编码后重新上传。");
            }
            List<ParentChunkDraft> parentDrafts = chunker.chunk(cleanText, fileName);
            if (parentDrafts.isEmpty()) {
                throw new BusinessException("文件没有可处理的文本内容");
            }

            int childCount = 0;
            for (ParentChunkDraft parentDraft : parentDrafts) {
                String parentTitle = TextEncodingSanitizer.cleanForRagContext(parentDraft.title());
                String parentContent = TextEncodingSanitizer.cleanForRagContext(parentDraft.content());
                RagParentChunk parentChunk = new RagParentChunk();
                parentChunk.setDocumentId(document.getId());
                parentChunk.setChunkNo(parentDraft.chunkNo());
                parentChunk.setTitle(parentTitle);
                parentChunk.setContent(parentContent);
                parentChunk.setTokenEstimate(estimateTokens(parentContent));
                parentChunkMapper.insert(parentChunk);

                for (ChildChunkDraft childDraft : parentDraft.children()) {
                    EsDocumentChunk childChunk = buildChildChunk(document, parentChunk, childDraft, fileName);
                    indexService.indexChildChunk(childChunk);
                    List<Double> embedding = embeddingService.embed(childChunk.getText());
                    indexService.storeEmbedding(childChunk, embedding);
                    childCount++;
                }
            }

            documentMapper.updateStatus(document.getId(), AgentConstants.DOCUMENT_STATUS_DONE, null, parentDrafts.size(), childCount);
            return response(document, AgentConstants.DOCUMENT_STATUS_DONE, parentDrafts.size(), childCount);
        } catch (Exception e) {
            log.error("RAG document ingest failed, documentId={}, fileName={}", document.getId(), fileName, e);
            documentMapper.updateStatus(document.getId(), AgentConstants.DOCUMENT_STATUS_FAILED, e.getMessage(), 0, 0);
            if (e instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException("文档处理失败：" + e.getMessage());
        }
    }

    private EsDocumentChunk buildChildChunk(RagDocument document,
                                            RagParentChunk parentChunk,
                                            ChildChunkDraft childDraft,
                                            String fileName) {
        String title = TextEncodingSanitizer.cleanForRagContext(childDraft.title());
        String content = TextEncodingSanitizer.cleanForRagContext(childDraft.content());
        EsDocumentChunk chunk = new EsDocumentChunk();
        chunk.setIndexName(elasticsearchIndexName);
        chunk.setChildChunkId("doc-" + document.getId() + "-parent-" + parentChunk.getId() + "-child-" + childDraft.childNo());
        chunk.setDocumentId(document.getId());
        chunk.setParentChunkId(parentChunk.getId());
        chunk.setParentChunkNo(parentChunk.getChunkNo());
        chunk.setChildChunkNo(childDraft.childNo());
        chunk.setFileName(fileName);
        chunk.setTitle(title);
        chunk.setText(content);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("documentId", document.getId());
        metadata.put("parentChunkId", parentChunk.getId());
        metadata.put("parentChunkNo", parentChunk.getChunkNo());
        metadata.put("childChunkNo", childDraft.childNo());
        metadata.put("fileName", fileName);
        metadata.put("fileType", document.getFileType());
        metadata.put("title", title);
        metadata.put("text", content);
        metadata.put("docCategory", docCategory(fileName));
        metadata.put("businessModule", businessModule(title, content));
        metadata.put("relatedTables", relatedTables(content));
        metadata.put("keywords", keywords(title, content));
        metadata.put("createTime", LocalDateTime.now().toString());
        chunk.setMetadata(metadata);
        return chunk;
    }

    private String docCategory(String fileName) {
        if (fileName == null) {
            return "未分类";
        }
        if (fileName.contains("安全")) {
            return "SQL 安全规则";
        }
        if (fileName.contains("业务流程")) {
            return "业务流程";
        }
        if (fileName.contains("数据库说明")) {
            return "数据库说明";
        }
        if (fileName.contains("表关系")) {
            return "表关系";
        }
        if (fileName.contains("详细说明")) {
            return "表字段说明";
        }
        if (fileName.contains("SQL 示例") || fileName.contains("自然语言")) {
            return "自然语言 SQL 示例";
        }
        return "项目文档";
    }

    private String businessModule(String title, String content) {
        String text = (title == null ? "" : title) + "\n" + (content == null ? "" : content);
        if (text.contains("采购")) {
            return "采购管理";
        }
        if (text.contains("销售")) {
            return "销售管理";
        }
        if (text.contains("入库")) {
            return "入库管理";
        }
        if (text.contains("出库")) {
            return "出库管理";
        }
        if (text.contains("调拨")) {
            return "库存调拨";
        }
        if (text.contains("盘点")) {
            return "库存盘点";
        }
        if (text.contains("库存")) {
            return "库存管理";
        }
        if (text.contains("仓库") || text.contains("库位")) {
            return "仓库库位";
        }
        if (text.contains("通知")) {
            return "消息通知";
        }
        return "通用";
    }

    private List<String> relatedTables(String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        List<String> tables = List.of(
                "user", "warehouse", "location", "product", "supplier", "customer",
                "inventory", "inventory_flow", "purchase_order", "purchase_order_item",
                "sales_order", "sales_order_item", "stock_in", "stock_in_item",
                "stock_out", "stock_out_item", "inventory_transfer", "inventory_transfer_item",
                "stock_take", "stock_take_item", "biz_notification", "system_setting"
        );
        return tables.stream().filter(content::contains).toList();
    }

    private List<String> keywords(String title, String content) {
        String text = (title == null ? "" : title) + "\n" + (content == null ? "" : content);
        List<String> candidates = List.of(
                "库存", "锁定库存", "可用库存", "采购", "销售", "入库", "出库", "调拨", "盘点",
                "仓库", "库位", "商品", "供应商", "客户", "通知", "审批", "SQL", "报表"
        );
        return candidates.stream().filter(text::contains).toList();
    }

    private DocumentReader findReader(MultipartFile file) {
        return readers.stream()
                .filter(reader -> reader.supports(file))
                .findFirst()
                .orElseThrow(() -> new BusinessException("暂不支持该文件类型"));
    }

    private AgentDocumentUploadResponse response(RagDocument document, String status, int parentCount, int childCount) {
        AgentDocumentUploadResponse response = new AgentDocumentUploadResponse();
        response.setDocumentId(document.getId());
        response.setFileName(document.getFileName());
        response.setStatus(status);
        response.setParentChunkCount(parentCount);
        response.setChildChunkCount(childCount);
        response.setFileSize(document.getFileSize());
        return response;
    }

    private String buildDocumentIngestLockKey(String fileHash) {
        if (fileHash == null || fileHash.isBlank()) {
            return "rag-document:ingest:empty";
        }
        return "rag-document:ingest:" + fileHash;
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new BusinessException("上传文件超过大小限制");
        }
        String extension = fileType(sanitizeFileName(file.getOriginalFilename()));
        if (allowedExtensions == null || allowedExtensions.stream()
                .map(item -> item == null ? "" : item.trim().toLowerCase())
                .noneMatch(extension::equals)) {
            throw new BusinessException("暂不支持该文件类型");
        }
    }

    // 处理文件路径并去除非法字符，返回文件名
    private String sanitizeFileName(String originalFileName) {
        if (originalFileName == null || originalFileName.isBlank()) {
            return "untitled.txt";
        }
        String normalized = originalFileName.replace('\\', '/');
        String fileName = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        return fileName.isBlank() ? "untitled.txt" : fileName;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (Exception e) {
            throw new BusinessException("读取上传文件失败：" + e.getMessage());
        }
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception e) {
            throw new BusinessException("计算文件指纹失败：" + e.getMessage());
        }
    }

    private String fileType(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "txt";
        }
        return fileName.substring(index + 1).toLowerCase();
    }

    private int estimateTokens(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return Math.max(1, text.length() / 2);
    }
}

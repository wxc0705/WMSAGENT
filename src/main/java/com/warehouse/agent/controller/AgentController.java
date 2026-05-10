package com.warehouse.agent.controller;

import com.warehouse.agent.AgentConstants;
import com.warehouse.common.BusinessException;
import com.warehouse.common.RequestUserContext;
import com.warehouse.common.Result;
import com.warehouse.agent.dto.AgentChatRequest;
import com.warehouse.agent.dto.AgentDocumentUploadResponse;
import com.warehouse.agent.service.AgentChatService;
import com.warehouse.service.PermissionService;
import com.warehouse.agent.service.RagIngestionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private static final Logger log = LoggerFactory.getLogger(AgentController.class);

    private final AgentChatService chatService;
    private final RagIngestionService ingestionService;
    private final PermissionService permissionService;

    /**
     * 注入 Agent 第一阶段需要的核心服务。
     * chatService 负责统一流式会话，ingestionService 负责文档入库。
     */
    public AgentController(AgentChatService chatService,
                           RagIngestionService ingestionService,
                           PermissionService permissionService) {
        this.chatService = chatService;
        this.ingestionService = ingestionService;
        this.permissionService = permissionService;
    }

    // 会话删除
    @DeleteMapping("/conversations/{conversationId}")
    public Result<Void> deleteConversation(@PathVariable Long conversationId,
                                           HttpServletRequest servletRequest) {
        try {
            chatService.deleteConversation(conversationId, RequestUserContext.currentUserId(servletRequest));
            return Result.success();
        } catch (BusinessException e) {
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("Agent conversation delete failed, conversationId={}", conversationId, e);
            return Result.error("会话删除失败，请稍后重试");
        }
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_PLAIN_VALUE)
    public StreamingResponseBody chatStream(@Valid @RequestBody AgentChatRequest request,
                                            HttpServletRequest servletRequest,
                                            HttpServletResponse servletResponse) {

        // 获取当前登录用户 ID。
        Long userId = RequestUserContext.currentUserId(servletRequest);
        // 获取当前登录的用户角色。
        String userRole = RequestUserContext.currentUserRole(servletRequest);

        // 处理用户问题，返回流式回答对象
        AgentChatService.AgentTextStream stream =
                chatService.streamChatText(request, userId, userRole);

        //
        Long conversationId = stream.conversationId();

        prepareStreamResponse(servletResponse, conversationId);

        StreamingResponseBody responseBody = writeStream(stream, servletResponse);

        return responseBody;
    }

    /**
     * 文档上传接口。
     * 上传后会读取、清洗、父子分块，并按配置写入 MySQL、Elasticsearch 和 PGvector。
     */
    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<AgentDocumentUploadResponse> upload(@RequestPart("file") MultipartFile file,
                                                      HttpServletRequest servletRequest) {
        try {
            if (!permissionService.hasActionPermission(RequestUserContext.currentUserRole(servletRequest), "chatAI", "upload")) {
                throw new BusinessException("仅管理员可以上传知识库文档");
            }
            return Result.success(ingestionService.ingest(file, RequestUserContext.currentUserId(servletRequest)));
        } catch (BusinessException e) {
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error("Agent document upload failed", e);
            return Result.error("文档上传处理失败，请稍后重试");
        }
    }

    /**
     * 将 Agent 生成的文本片段逐段写入响应流。
     * 每写一段就 flush，避免 Spring MVC 把文本聚合到请求结束后才返回给浏览器。
     */
    private StreamingResponseBody writeStream(AgentChatService.AgentTextStream stream, HttpServletResponse response) {
        return outputStream -> {
            for (String chunk : stream.content().toIterable()) {
                if (chunk == null || chunk.isEmpty()) {
                    continue;
                }
                outputStream.write(chunk.getBytes(StandardCharsets.UTF_8));
                outputStream.flush();
                response.flushBuffer();
            }
        };
    }

    // 配置响应头
    private void prepareStreamResponse(HttpServletResponse response, Long conversationId) {
        response.setCharacterEncoding("UTF-8");
        response.setHeader(AgentConstants.HEADER_CONVERSATION_ID, String.valueOf(conversationId));
        response.setHeader(AgentConstants.HEADER_EXPOSE_HEADERS, AgentConstants.HEADER_CONVERSATION_ID);
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader(AgentConstants.HEADER_ACCEL_BUFFERING, "no");
    }

}

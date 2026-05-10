package com.warehouse.agent.dto;

import lombok.Data;
import jakarta.validation.constraints.NotBlank;

@Data
public class AgentChatRequest {
    private Long conversationId; // 会话 ID，为空表示创建新会话

    @NotBlank(message = "问题内容不能为空")
    private String message; // 用户输入的问题内容
}

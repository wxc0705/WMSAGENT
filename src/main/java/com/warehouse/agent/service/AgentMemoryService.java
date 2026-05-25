package com.warehouse.agent.service;

import com.warehouse.common.BusinessException;
import com.warehouse.agent.entity.AgentConversation;
import com.warehouse.agent.entity.AgentEntityMemory;
import com.warehouse.agent.entity.AgentMessage;
import com.warehouse.agent.mapper.AgentConversationMapper;
import com.warehouse.agent.mapper.AgentEntityMemoryMapper;
import com.warehouse.agent.mapper.AgentMessageMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AgentMemoryService {

    private final AgentConversationMapper conversationMapper;
    private final AgentMessageMapper messageMapper;
    private final AgentEntityMemoryMapper entityMemoryMapper;

    public AgentMemoryService(AgentConversationMapper conversationMapper,
                              AgentMessageMapper messageMapper,
                              AgentEntityMemoryMapper entityMemoryMapper) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.entityMemoryMapper = entityMemoryMapper;
    }

    @Transactional
    public AgentConversation ensureConversation(Long conversationId, Long userId, String firstMessage) {
        if (userId == null) {
            throw new BusinessException("无法获取当前登录用户");
        }
        if (conversationId != null) {
            // 查找会话历史
            AgentConversation conversation = conversationMapper.findById(conversationId);
            if (conversation == null) {
                throw new BusinessException("会话不存在");
            }
            if (!conversation.getUserId().equals(userId)) {
                throw BusinessException.forbidden("不能访问其他用户的会话");
            }

            // 更新会话历史
            conversationMapper.touch(conversationId);
            return conversation;
        }

        // 会话历史 dto
        AgentConversation conversation = new AgentConversation();
        conversation.setUserId(userId);
        conversation.setTitle(buildTitle(firstMessage));
        conversation.setSummary("");

        // 创建新会话历史
        conversationMapper.insert(conversation);
        return conversation;
    }

    @Transactional
    public void saveMessage(Long conversationId, Long userId, String role, String content, String messageType) {
        if (conversationId == null || userId == null) {
            throw new BusinessException("会话消息缺少必要参数");
        }

        // 会话消息 dto
        AgentMessage message = new AgentMessage();
        message.setConversationId(conversationId);
        message.setUserId(userId);
        message.setRole(role);
        message.setContent(content);
        message.setMessageType(messageType);

        // 保存会话消息
        messageMapper.insert(message);

        // 更新会话历史时间
        conversationMapper.touch(conversationId);
    }

    // 获取 conversationId 会话历史
    public List<AgentMessage> recentMessages(Long conversationId, int limit) {
        return messageMapper.selectRecent(conversationId, Math.max(1, limit));
    }

    public List<AgentEntityMemory> recentEntities(Long conversationId, int limit) {
        if (conversationId == null) {
            return List.of();
        }
        return entityMemoryMapper.selectRecent(conversationId, Math.max(1, limit));
    }

    @Transactional
    public void updateSummary(Long conversationId, String summary) {
        if (conversationId == null) {
            return;
        }
        conversationMapper.updateSummary(conversationId, summary == null ? "" : summary);
    }

    @Transactional
    public void rememberEntities(Long conversationId, Long userId, List<AgentEntityMemory> entities) {
        if (conversationId == null || userId == null || entities == null || entities.isEmpty()) {
            return;
        }

        // 实体记忆只保存业务对象锚点；下一轮的金额、库存等事实仍然必须重新查工具或 SQL。
        for (AgentEntityMemory entity : entities) {
            if (entity == null || entity.getEntityType() == null || entity.getEntityType().isBlank()
                    || entity.getEntityKey() == null || entity.getEntityKey().isBlank()) {
                continue;
            }
            entity.setConversationId(conversationId);
            entity.setUserId(userId);
            entityMemoryMapper.upsert(entity);
        }
        conversationMapper.touch(conversationId);
    }

    @Transactional
    public void deleteConversation(Long conversationId, Long userId) {
        if (conversationId == null) {
            throw new BusinessException("会话不存在");
        }
        if (userId == null) {
            throw new BusinessException("无法获取当前登录用户");
        }

        AgentConversation conversation = conversationMapper.findById(conversationId);
        if (conversation == null) {
            throw new BusinessException("会话不存在");
        }
        if (!conversation.getUserId().equals(userId)) {
            throw BusinessException.forbidden("不能删除其他用户的会话");
        }

        entityMemoryMapper.deleteByConversationId(conversationId);
        messageMapper.deleteByConversationId(conversationId);
        int deleted = conversationMapper.deleteById(conversationId);
        if (deleted <= 0) {
            throw new BusinessException("会话删除失败");
        }
    }


    // 处理会话标题
    private String buildTitle(String message) {
        if (message == null || message.isBlank()) {
            return "新会话";
        }
        String title = message.trim().replaceAll("\\s+", " ");
        return title.length() > 40 ? title.substring(0, 40) : title;
    }
}

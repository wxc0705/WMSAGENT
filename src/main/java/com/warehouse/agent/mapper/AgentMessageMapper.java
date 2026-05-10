package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.AgentMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AgentMessageMapper {
    int insert(AgentMessage message);

    // 获取最近 limit 条会话消息
    List<AgentMessage> selectRecent(@Param("conversationId") Long conversationId,
                                    @Param("limit") Integer limit);

    int deleteByConversationId(@Param("conversationId") Long conversationId);
}

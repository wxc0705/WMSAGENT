package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.AgentEntityMemory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AgentEntityMemoryMapper {
    int upsert(AgentEntityMemory memory);

    List<AgentEntityMemory> selectRecent(@Param("conversationId") Long conversationId,
                                         @Param("limit") Integer limit);

    int deleteByConversationId(@Param("conversationId") Long conversationId);
}

package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.AgentConversation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AgentConversationMapper {
    int insert(AgentConversation conversation);

    AgentConversation findById(@Param("id") Long id);

    int updateTitle(@Param("id") Long id,
                    @Param("title") String title);

    int updateSummary(@Param("id") Long id,
                      @Param("summary") String summary);

    int touch(@Param("id") Long id);

    int deleteById(@Param("id") Long id);
}

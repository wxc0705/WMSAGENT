package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.AgentTrace;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AgentTraceMapper {
    int insert(AgentTrace trace);

    // 修改agent_trace中的 corrected_question字段
    int updateCorrection(@Param("id") Long id,
                         @Param("correctedQuestion") String correctedQuestion);

    int updateRoute(@Param("id") Long id,
                    @Param("route") String route);

    int complete(@Param("id") Long id,
                 @Param("intent") String intent,
                 @Param("answer") String answer,
                 @Param("success") Boolean success,
                 @Param("errorMessage") String errorMessage,
                 @Param("durationMs") Long durationMs);

    AgentTrace findById(@Param("id") Long id);

    List<AgentTrace> selectList(@Param("userId") Long userId,
                                @Param("admin") Boolean admin,
                                @Param("route") String route,
                                @Param("success") Boolean success,
                                @Param("keyword") String keyword,
                                @Param("limit") Integer limit);
}

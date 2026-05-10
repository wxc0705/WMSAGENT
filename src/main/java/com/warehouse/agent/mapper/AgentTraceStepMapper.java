package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.AgentTraceStep;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AgentTraceStepMapper {
    //
    int insert(AgentTraceStep step);

    List<AgentTraceStep> selectByTraceId(@Param("traceId") Long traceId);

    int deleteByTraceId(@Param("traceId") Long traceId);
}

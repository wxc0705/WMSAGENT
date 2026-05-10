package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.RagParentChunk;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface RagParentChunkMapper {
    int insert(RagParentChunk chunk);

    List<RagParentChunk> selectByIds(@Param("ids") List<Long> ids);
}

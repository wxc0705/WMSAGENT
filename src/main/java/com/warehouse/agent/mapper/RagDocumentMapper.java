package com.warehouse.agent.mapper;

import com.warehouse.agent.entity.RagDocument;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RagDocumentMapper {
    int insert(RagDocument document);

    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("errorMessage") String errorMessage,
                     @Param("parentChunkCount") Integer parentChunkCount,
                     @Param("childChunkCount") Integer childChunkCount);
}

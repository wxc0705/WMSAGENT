package com.warehouse.mapper;

import com.warehouse.entity.SalesOrder;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SalesOrderMapper {
    List<SalesOrder> selectAll();

    List<SalesOrder> selectByCondition(@Param("search") String search,
                                       @Param("status") String status,
                                       @Param("outStatus") String outStatus,
                                       @Param("customerId") Long customerId,
                                       @Param("warehouseId") Long warehouseId,
                                       @Param("startDate") String startDate,
                                       @Param("endDate") String endDate);

    List<SalesOrder> selectPage(@Param("search") String search,
                                @Param("status") String status,
                                @Param("outStatus") String outStatus,
                                @Param("customerId") Long customerId,
                                @Param("warehouseId") Long warehouseId,
                                @Param("startDate") String startDate,
                                @Param("endDate") String endDate,
                                @Param("limit") int limit,
                                @Param("offset") int offset);

    long countByCondition(@Param("search") String search,
                          @Param("status") String status,
                          @Param("outStatus") String outStatus,
                          @Param("customerId") Long customerId,
                          @Param("warehouseId") Long warehouseId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);

    SalesOrder selectById(Long id);

    int insert(SalesOrder salesOrder);

    int update(SalesOrder salesOrder);

    int audit(@Param("id") Long id,
              @Param("status") String status,
              @Param("auditUser") Long auditUser,
              @Param("auditRemark") String auditRemark);

    int updateOutStatus(@Param("id") Long id, @Param("outStatus") String outStatus);

    int markOutApplied(@Param("id") Long id, @Param("userId") Long userId);

    int delete(Long id);
}

package com.warehouse.mapper;

import com.warehouse.entity.PurchaseOrder;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PurchaseOrderMapper {
    List<PurchaseOrder> selectAll();

    List<PurchaseOrder> selectByCondition(@Param("search") String search,
                                          @Param("status") String status,
                                          @Param("inStatus") String inStatus,
                                          @Param("supplierId") Long supplierId,
                                          @Param("warehouseId") Long warehouseId,
                                          @Param("startDate") String startDate,
                                          @Param("endDate") String endDate);

    List<PurchaseOrder> selectPage(@Param("search") String search,
                                   @Param("status") String status,
                                   @Param("inStatus") String inStatus,
                                   @Param("supplierId") Long supplierId,
                                   @Param("warehouseId") Long warehouseId,
                                   @Param("startDate") String startDate,
                                   @Param("endDate") String endDate,
                                   @Param("limit") int limit,
                                   @Param("offset") int offset);

    long countByCondition(@Param("search") String search,
                          @Param("status") String status,
                          @Param("inStatus") String inStatus,
                          @Param("supplierId") Long supplierId,
                          @Param("warehouseId") Long warehouseId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);

    PurchaseOrder selectById(Long id);

    int insert(PurchaseOrder purchaseOrder);

    int update(PurchaseOrder purchaseOrder);

    int audit(@Param("id") Long id,
              @Param("status") String status,
              @Param("auditUser") Long auditUser,
              @Param("auditRemark") String auditRemark);

    int updateInStatus(@Param("id") Long id, @Param("inStatus") String inStatus);

    int markInApplied(@Param("id") Long id, @Param("userId") Long userId);

    int delete(Long id);
}

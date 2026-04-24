package com.warehouse.mapper;

import com.warehouse.entity.PurchaseOrderItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PurchaseOrderItemMapper {
    List<PurchaseOrderItem> selectByOrderId(@Param("orderId") Long orderId);

    PurchaseOrderItem selectById(@Param("id") Long id);

    int insert(PurchaseOrderItem purchaseOrderItem);

    int update(PurchaseOrderItem purchaseOrderItem);

    int increaseReceivedQty(@Param("id") Long id, @Param("quantity") Integer quantity);

    int deleteByOrderId(@Param("orderId") Long orderId);

    int delete(@Param("id") Long id);
}

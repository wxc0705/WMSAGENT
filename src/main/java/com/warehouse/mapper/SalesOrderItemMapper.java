package com.warehouse.mapper;

import com.warehouse.entity.SalesOrderItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SalesOrderItemMapper {
    List<SalesOrderItem> selectByOrderId(@Param("orderId") Long orderId);

    SalesOrderItem selectById(@Param("id") Long id);

    int insert(SalesOrderItem salesOrderItem);

    int update(SalesOrderItem salesOrderItem);

    int increaseShippedQty(@Param("id") Long id, @Param("quantity") Integer quantity);

    int delete(@Param("id") Long id);

    int deleteByOrderId(@Param("orderId") Long orderId);
}

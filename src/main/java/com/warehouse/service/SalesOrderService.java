package com.warehouse.service;

import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;

import java.util.List;

public interface SalesOrderService {
    List<SalesOrder> list(String search,
                          String status,
                          String outStatus,
                          Long customerId,
                          Long warehouseId,
                          String startDate,
                          String endDate);

    SalesOrder getById(Long id);

    List<SalesOrderItem> getItemsByOrderId(Long orderId);

    void add(SalesOrder salesOrder, List<SalesOrderItem> items);

    void update(SalesOrder salesOrder, List<SalesOrderItem> items);

    void audit(Long id, String status, Long auditUser, String auditRemark);

    void delete(Long id);
}

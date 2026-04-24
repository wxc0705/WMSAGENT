package com.warehouse.service;

import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;

import java.util.List;

public interface SalesOrderService {
    List<SalesOrder> list();

    SalesOrder getById(Long id);

    List<SalesOrderItem> getItemsByOrderId(Long orderId);

    void add(SalesOrder salesOrder, List<SalesOrderItem> items);

    void update(SalesOrder salesOrder);

    void audit(Long id, String status, Long auditUser, String auditRemark);

    void delete(Long id);
}

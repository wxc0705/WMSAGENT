package com.warehouse.service;

import com.warehouse.common.PageResult;
import com.warehouse.entity.PurchaseOrder;
import com.warehouse.entity.PurchaseOrderItem;

import java.util.List;

public interface PurchaseOrderService {
    List<PurchaseOrder> list(String search,
                             String status,
                             String inStatus,
                             Long supplierId,
                             Long warehouseId,
                             String startDate,
                             String endDate);

    PageResult<PurchaseOrder> page(String search,
                                   String status,
                                   String inStatus,
                                   Long supplierId,
                                   Long warehouseId,
                                   String startDate,
                                   String endDate,
                                   Integer page,
                                   Integer pageSize);

    PurchaseOrder getById(Long id);

    List<PurchaseOrderItem> getItemsByOrderId(Long orderId);

    void add(PurchaseOrder purchaseOrder, List<PurchaseOrderItem> items);

    void update(PurchaseOrder purchaseOrder, List<PurchaseOrderItem> items);

    void audit(Long id, String status, Long auditUser, String auditRemark);

    void delete(Long id);
}

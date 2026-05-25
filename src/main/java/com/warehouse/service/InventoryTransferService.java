package com.warehouse.service;

import com.warehouse.common.PageResult;
import com.warehouse.dto.SalesTransferRequestDTO;
import com.warehouse.entity.InventoryTransfer;
import com.warehouse.entity.InventoryTransferItem;

import java.util.List;

public interface InventoryTransferService {
    List<InventoryTransfer> list(String search,
                                 String status,
                                 Long warehouseId,
                                 String startDate,
                                 String endDate);

    PageResult<InventoryTransfer> page(String search,
                                       String status,
                                       Long warehouseId,
                                       String startDate,
                                       String endDate,
                                       Integer page,
                                       Integer pageSize);

    InventoryTransfer getById(Long id);

    List<InventoryTransferItem> getItemsByTransferId(Long transferId);

    void add(InventoryTransfer inventoryTransfer, List<InventoryTransferItem> items);

    void requestFromSalesOrder(SalesTransferRequestDTO request, Long userId);

    void update(InventoryTransfer inventoryTransfer, List<InventoryTransferItem> items);

    void finish(Long id, Long userId);

    void delete(Long id);
}

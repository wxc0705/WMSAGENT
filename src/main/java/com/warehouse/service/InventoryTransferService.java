package com.warehouse.service;

import com.warehouse.entity.InventoryTransfer;
import com.warehouse.entity.InventoryTransferItem;

import java.util.List;

public interface InventoryTransferService {
    List<InventoryTransfer> list();

    InventoryTransfer getById(Long id);

    List<InventoryTransferItem> getItemsByTransferId(Long transferId);

    void add(InventoryTransfer inventoryTransfer, List<InventoryTransferItem> items);

    void update(InventoryTransfer inventoryTransfer);

    void finish(Long id, Long userId);

    void delete(Long id);
}

package com.warehouse.mapper;

import com.warehouse.entity.InventoryTransferItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface InventoryTransferItemMapper {
    List<InventoryTransferItem> selectByTransferId(@Param("transferId") Long transferId);

    int insert(InventoryTransferItem inventoryTransferItem);

    int update(InventoryTransferItem inventoryTransferItem);

    int delete(@Param("id") Long id);

    int deleteByTransferId(@Param("transferId") Long transferId);
}

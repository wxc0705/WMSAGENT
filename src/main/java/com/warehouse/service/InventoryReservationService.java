package com.warehouse.service;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Inventory;
import com.warehouse.entity.InventoryReservation;
import com.warehouse.entity.InventoryTransferItem;
import com.warehouse.entity.StockOutItem;
import com.warehouse.mapper.InventoryMapper;
import com.warehouse.mapper.InventoryReservationMapper;
import org.springframework.stereotype.Service;

@Service
public class InventoryReservationService {

    private static final String STOCK_OUT = "STOCK_OUT";
    private static final String TRANSFER = "TRANSFER";

    private final InventoryReservationMapper reservationMapper;
    private final InventoryMapper inventoryMapper;

    public InventoryReservationService(InventoryReservationMapper reservationMapper, InventoryMapper inventoryMapper) {
        this.reservationMapper = reservationMapper;
        this.inventoryMapper = inventoryMapper;
    }

    public void createStockOutReservation(Long stockOutId, StockOutItem item, Long warehouseId) {
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), warehouseId, item.getLocationId());
        createReservation(STOCK_OUT, stockOutId, item.getId(), inventory, item.getProductId(),
                warehouseId, item.getLocationId(), item.getQuantity());
    }

    public void createTransferReservation(Long transferId, InventoryTransferItem item) {
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), item.getFromWarehouseId(), item.getFromLocationId());
        createReservation(TRANSFER, transferId, item.getId(), inventory, item.getProductId(),
                item.getFromWarehouseId(), item.getFromLocationId(), item.getQuantity());
    }

    public void consumeStockOutReservation(Long stockOutItemId) {
        consumeReservation(STOCK_OUT, stockOutItemId);
    }

    public void consumeTransferReservation(Long transferItemId) {
        consumeReservation(TRANSFER, transferItemId);
    }

    public void releaseTransferReservation(Long transferItemId) {
        releaseReservation(TRANSFER, transferItemId);
    }

    private void createReservation(String bizType,
                                   Long bizId,
                                   Long bizItemId,
                                   Inventory inventory,
                                   Long productId,
                                   Long warehouseId,
                                   Long locationId,
                                   Integer quantity) {
        if (inventory == null) {
            throw new BusinessException("锁定库存明细不存在，请刷新后重试");
        }
        InventoryReservation reservation = new InventoryReservation();
        reservation.setBizType(bizType);
        reservation.setBizId(bizId);
        reservation.setBizItemId(bizItemId);
        reservation.setInventoryId(inventory.getId());
        reservation.setProductId(productId);
        reservation.setWarehouseId(warehouseId);
        reservation.setLocationId(locationId);
        reservation.setQuantity(quantity);
        reservation.setStatus("LOCKED");
        reservationMapper.insert(reservation);
    }

    private void consumeReservation(String bizType, Long bizItemId) {
        int updated = reservationMapper.markConsumed(bizType, bizItemId);
        if (updated == 0) {
            throw new BusinessException("库存预留记录不存在或状态已变化，请刷新后重试");
        }
    }

    private void releaseReservation(String bizType, Long bizItemId) {
        int updated = reservationMapper.markReleased(bizType, bizItemId);
        if (updated == 0) {
            throw new BusinessException("库存预留记录不存在或状态已变化，请刷新后重试");
        }
    }
}

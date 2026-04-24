package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.*;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.InventoryTransferService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class InventoryTransferServiceImpl implements InventoryTransferService {

    @Resource
    private InventoryTransferMapper inventoryTransferMapper;

    @Resource
    private InventoryTransferItemMapper inventoryTransferItemMapper;

    @Resource
    private InventoryMapper inventoryMapper;

    @Resource
    private InventoryFlowMapper inventoryFlowMapper;

    @Resource
    private ProductMapper productMapper;

    @Resource
    private WarehouseMapper warehouseMapper;

    @Resource
    private LocationMapper locationMapper;

    @Resource
    private BusinessNotificationPublisher notificationPublisher;

    @Override
    public List<InventoryTransfer> list() {
        return inventoryTransferMapper.selectAll();
    }

    @Override
    public InventoryTransfer getById(Long id) {
        return inventoryTransferMapper.selectById(id);
    }

    @Override
    public List<InventoryTransferItem> getItemsByTransferId(Long transferId) {
        return inventoryTransferItemMapper.selectByTransferId(transferId);
    }

    @Override
    @Transactional
    public void add(InventoryTransfer inventoryTransfer, List<InventoryTransferItem> items) {
        if (inventoryTransfer == null) {
            throw new BusinessException("调拨单不能为空");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("调拨明细不能为空");
        }
        if (inventoryTransfer.getTransferNo() == null || inventoryTransfer.getTransferNo().isBlank()) {
            inventoryTransfer.setTransferNo(generateTransferNo());
        }
        if (inventoryTransfer.getStatus() == null || inventoryTransfer.getStatus().isBlank()) {
            inventoryTransfer.setStatus("PENDING");
        }
        inventoryTransfer.setTotalNum(items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum());
        inventoryTransferMapper.insert(inventoryTransfer);

        for (InventoryTransferItem item : items) {
            validateTransferItem(item);
            fillSnapshot(item);
            item.setTransferId(inventoryTransfer.getId());
            inventoryTransferItemMapper.insert(item);
        }
        publishTransferCreated(inventoryTransfer);
    }

    @Override
    @Transactional
    public void update(InventoryTransfer inventoryTransfer) {
        InventoryTransfer oldTransfer = inventoryTransferMapper.selectById(inventoryTransfer.getId());
        if (oldTransfer == null) {
            throw new BusinessException("调拨单不存在");
        }
        if (!"PENDING".equals(oldTransfer.getStatus())) {
            throw new BusinessException("只有待处理调拨单可以修改");
        }
        inventoryTransferMapper.update(inventoryTransfer);
    }

    @Override
    @Transactional
    public void finish(Long id, Long userId) {
        InventoryTransfer transfer = inventoryTransferMapper.selectById(id);
        if (transfer == null) {
            throw new BusinessException("调拨单不存在");
        }
        if (!"PENDING".equals(transfer.getStatus()) && !"APPROVED".equals(transfer.getStatus())) {
            throw new BusinessException("只有待处理或已审核调拨单可以执行");
        }
        if (inventoryTransferMapper.markExecuting(id) == 0) {
            throw new BusinessException("调拨单正在处理或状态已变化，请刷新后重试");
        }

        List<InventoryTransferItem> items = inventoryTransferItemMapper.selectByTransferId(id);
        if (items == null || items.isEmpty()) {
            throw new BusinessException("调拨明细不能为空");
        }

        for (InventoryTransferItem item : items) {
            applyTransferOut(transfer, item, userId);
            applyTransferIn(transfer, item, userId);
        }
        inventoryTransferMapper.finish(id, userId);
        publishTransferFinished(transfer);
    }

    private void publishTransferCreated(InventoryTransfer transfer) {
        NotificationMessage message = new NotificationMessage();
        message.setType("TRANSFER_CREATED");
        message.setTitle("新增库存调拨待处理");
        message.setContent("调拨单 " + transfer.getTransferNo() + " 已创建，待仓库专员执行，数量 " + defaultZero(transfer.getTotalNum()));
        message.setLevel("warning");
        message.setBusinessType("TRANSFER");
        message.setBusinessId(transfer.getId());
        message.setBusinessNo(transfer.getTransferNo());
        message.setRoute("/inventoryTransfer");
        message.setRoles(List.of("Administrator", "Warehouse Staff"));
        // 调拨创建后通知仓库角色；发布器会在事务提交后投递到角色队列。
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishTransferFinished(InventoryTransfer transfer) {
        NotificationMessage message = new NotificationMessage();
        message.setType("TRANSFER_FINISHED");
        message.setTitle("库存调拨已完成");
        message.setContent("调拨单 " + transfer.getTransferNo() + " 已执行完成，数量 " + defaultZero(transfer.getTotalNum()));
        message.setBusinessType("TRANSFER");
        message.setBusinessId(transfer.getId());
        message.setBusinessNo(transfer.getTransferNo());
        message.setRoute("/inventoryTransfer");
        message.setRoles(List.of("Administrator", "Warehouse Staff"));
        // 调拨出入库流水都写入后再通知，保证报表和库存台账已经可查。
        notificationPublisher.publishAfterCommit(message);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        InventoryTransfer transfer = inventoryTransferMapper.selectById(id);
        if (transfer == null) {
            throw new BusinessException("调拨单不存在");
        }
        if (!"PENDING".equals(transfer.getStatus()) && !"CANCELLED".equals(transfer.getStatus())) {
            throw new BusinessException("已执行调拨单不能删除");
        }
        inventoryTransferMapper.delete(id);
    }

    private void applyTransferOut(InventoryTransfer transfer, InventoryTransferItem item, Long userId) {
        if (item.getFromLocationId() == null) {
            applyTransferOutAutoAllocate(transfer, item, userId);
            return;
        }

        Inventory fromInventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), item.getFromWarehouseId(), item.getFromLocationId());
        if (fromInventory == null) {
            throw new BusinessException("指定调出库位库存不存在");
        }
        int beforeStock = defaultZero(fromInventory.getStockNum());
        int lockedNum = defaultZero(fromInventory.getLockedNum());
        if (beforeStock - lockedNum < item.getQuantity()) {
            throw new BusinessException("指定调出库位可用库存不足");
        }
        int updated = inventoryMapper.reduceStockById(fromInventory.getId(), item.getQuantity());
        if (updated == 0) {
            throw new BusinessException("指定调出库位可用库存不足，请刷新后重试");
        }

        writeFlow(
                "TRANSFER_OUT",
                transfer.getId(),
                item.getId(),
                item.getProductId(),
                item.getFromWarehouseId(),
                item.getFromLocationId(),
                -item.getQuantity(),
                beforeStock,
                beforeStock - item.getQuantity(),
                userId,
                "库存调出"
        );
    }

    private void applyTransferOutAutoAllocate(InventoryTransfer transfer, InventoryTransferItem item, Long userId) {
        int remaining = item.getQuantity();
        int availableTotal = 0;
        List<Inventory> inventories = inventoryMapper.findAvailableByProductWarehouse(
                item.getProductId(), item.getFromWarehouseId());

        for (Inventory inventory : inventories) {
            int beforeStock = defaultZero(inventory.getStockNum());
            int lockedNum = defaultZero(inventory.getLockedNum());
            int available = beforeStock - lockedNum;
            if (available <= 0) {
                continue;
            }

            availableTotal += available;
            int deductQty = Math.min(remaining, available);
            int updated = inventoryMapper.reduceStockById(inventory.getId(), deductQty);
            if (updated == 0) {
                throw new BusinessException("调出仓库可用库存已变化，请刷新后重试");
            }

            writeFlow(
                    "TRANSFER_OUT",
                    transfer.getId(),
                    item.getId(),
                    item.getProductId(),
                    item.getFromWarehouseId(),
                    inventory.getLocationId(),
                    -deductQty,
                    beforeStock,
                    beforeStock - deductQty,
                    userId,
                    "库存调出"
            );

            remaining -= deductQty;
            if (remaining == 0) {
                return;
            }
        }

        throw new BusinessException("调出仓库可用库存不足：商品ID=" + item.getProductId()
                + "，仓库ID=" + item.getFromWarehouseId()
                + "，可用=" + availableTotal
                + "，需要=" + item.getQuantity());
    }

    private void applyTransferIn(InventoryTransfer transfer, InventoryTransferItem item, Long userId) {
        ensureTransferInLocationAllowed(item.getProductId(), item.getToWarehouseId(), item.getToLocationId());

        Inventory toInventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), item.getToWarehouseId(), item.getToLocationId());
        int beforeStock = 0;
        int afterStock;
        if (toInventory == null) {
            toInventory = new Inventory();
            toInventory.setProductId(item.getProductId());
            toInventory.setWarehouseId(item.getToWarehouseId());
            toInventory.setLocationId(item.getToLocationId());
            toInventory.setStockNum(item.getQuantity());
            toInventory.setLockedNum(0);
            inventoryMapper.insert(toInventory);
            afterStock = item.getQuantity();
        } else {
            beforeStock = defaultZero(toInventory.getStockNum());
            inventoryMapper.addStockById(toInventory.getId(), item.getQuantity());
            afterStock = beforeStock + item.getQuantity();
        }

        writeFlow(
                "TRANSFER_IN",
                transfer.getId(),
                item.getId(),
                item.getProductId(),
                item.getToWarehouseId(),
                item.getToLocationId(),
                item.getQuantity(),
                beforeStock,
                afterStock,
                userId,
                "库存调入"
        );
    }

    private void writeFlow(String bizType, Long bizId, Long bizItemId, Long productId, Long warehouseId,
                           Long locationId, Integer changeNum, Integer beforeStock, Integer afterStock,
                           Long userId, String remark) {
        InventoryFlow flow = new InventoryFlow();
        flow.setBizType(bizType);
        flow.setBizId(bizId);
        InventoryTransfer transfer = inventoryTransferMapper.selectById(bizId);
        flow.setSourceNo(transfer == null ? null : transfer.getTransferNo());
        flow.setBizItemId(bizItemId);
        flow.setProductId(productId);
        flow.setWarehouseId(warehouseId);
        flow.setLocationId(locationId);
        flow.setChangeNum(changeNum);
        flow.setBeforeStock(beforeStock);
        flow.setAfterStock(afterStock);
        flow.setOperatorId(userId);
        flow.setRemark(remark);
        inventoryFlowMapper.insert(flow);
    }

    private void validateTransferItem(InventoryTransferItem item) {
        Product product = productMapper.findById(item.getProductId());
        if (product == null) {
            throw new BusinessException("商品不存在");
        }
        if (item.getQuantity() == null || item.getQuantity() <= 0) {
            throw new BusinessException("调拨数量必须大于0");
        }
        if (warehouseMapper.findById(item.getFromWarehouseId()) == null
                || warehouseMapper.findById(item.getToWarehouseId()) == null) {
            throw new BusinessException("调拨仓库不存在");
        }

        validateLocation(item.getFromWarehouseId(), item.getFromLocationId());
        validateLocation(item.getToWarehouseId(), item.getToLocationId());
        ensureTransferInLocationAllowed(item.getProductId(), item.getToWarehouseId(), item.getToLocationId());

        if (item.getFromWarehouseId().equals(item.getToWarehouseId())
                && ((item.getFromLocationId() == null && item.getToLocationId() == null)
                || (item.getFromLocationId() != null && item.getFromLocationId().equals(item.getToLocationId())))) {
            throw new BusinessException("调出和调入位置不能相同");
        }
    }

    private void validateLocation(Long warehouseId, Long locationId) {
        if (locationId == null) {
            return;
        }
        Location location = locationMapper.findById(locationId);
        if (location == null || !warehouseId.equals(location.getWarehouseId())) {
            throw new BusinessException("库位不属于指定仓库");
        }
        if (!Integer.valueOf(1).equals(location.getStatus())) {
            throw new BusinessException("库位已停用，不能用于调拨");
        }
    }

    private void ensureTransferInLocationAllowed(Long productId, Long warehouseId, Long locationId) {
        if (locationId == null) {
            throw new BusinessException("调入库位不能为空");
        }
        Location location = locationMapper.findById(locationId);
        if (location == null || !warehouseId.equals(location.getWarehouseId())) {
            throw new BusinessException("调入库位不属于指定调入仓库");
        }
        if (!Integer.valueOf(1).equals(location.getStatus())) {
            throw new BusinessException("调入库位已停用");
        }
        Inventory occupied = inventoryMapper.findOccupiedByLocationForOtherProduct(warehouseId, locationId, productId);
        if (occupied != null) {
            throw new BusinessException("调入库位已被其他商品占用，只允许调入空库位或同商品库位");
        }
    }

    private void fillSnapshot(InventoryTransferItem item) {
        Product product = productMapper.findById(item.getProductId());
        item.setProductName(product.getProductName());
        item.setSkuCode(product.getSkuCode());
        item.setSpec(product.getSpec());
        item.setUnit(product.getUnit());
    }

    private int defaultZero(Integer value) {
        return value == null ? 0 : value;
    }

    private String generateTransferNo() {
        return "TR" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }
}

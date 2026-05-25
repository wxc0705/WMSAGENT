package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.dto.SalesTransferRequestDTO;
import com.warehouse.entity.*;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.InventoryReservationService;
import com.warehouse.service.InventoryTransferService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class InventoryTransferServiceImpl implements InventoryTransferService {

    private final InventoryTransferMapper inventoryTransferMapper;

    private final InventoryTransferItemMapper inventoryTransferItemMapper;

    private final InventoryMapper inventoryMapper;

    private final InventoryReservationService inventoryReservationService;

    private final InventoryFlowMapper inventoryFlowMapper;

    private final ProductMapper productMapper;

    private final WarehouseMapper warehouseMapper;

    private final LocationMapper locationMapper;

    private final SalesOrderMapper salesOrderMapper;

    private final SalesOrderItemMapper salesOrderItemMapper;

    private final BusinessNotificationPublisher notificationPublisher;

    private final BusinessNoGenerator businessNoGenerator;

    public InventoryTransferServiceImpl(InventoryTransferMapper inventoryTransferMapper, InventoryTransferItemMapper inventoryTransferItemMapper, InventoryMapper inventoryMapper, InventoryReservationService inventoryReservationService, InventoryFlowMapper inventoryFlowMapper, ProductMapper productMapper, WarehouseMapper warehouseMapper, LocationMapper locationMapper, SalesOrderMapper salesOrderMapper, SalesOrderItemMapper salesOrderItemMapper, BusinessNotificationPublisher notificationPublisher, BusinessNoGenerator businessNoGenerator) {
        this.inventoryTransferMapper = inventoryTransferMapper;
        this.inventoryTransferItemMapper = inventoryTransferItemMapper;
        this.inventoryMapper = inventoryMapper;
        this.inventoryReservationService = inventoryReservationService;
        this.inventoryFlowMapper = inventoryFlowMapper;
        this.productMapper = productMapper;
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
        this.salesOrderMapper = salesOrderMapper;
        this.salesOrderItemMapper = salesOrderItemMapper;
        this.notificationPublisher = notificationPublisher;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public List<InventoryTransfer> list(String search,
                                        String status,
                                        Long warehouseId,
                                        String startDate,
                                        String endDate) {
        if (isBlank(search)
                && isBlank(status)
                && warehouseId == null
                && isBlank(startDate)
                && isBlank(endDate)) {
            return inventoryTransferMapper.selectAll();
        }
        return inventoryTransferMapper.selectByCondition(
                trimToNull(search),
                trimToNull(status),
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
    }

    @Override
    public PageResult<InventoryTransfer> page(String search,
                                              String status,
                                              Long warehouseId,
                                              String startDate,
                                              String endDate,
                                              Integer page,
                                              Integer pageSize) {
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<InventoryTransfer> records = inventoryTransferMapper.selectPage(
                trimToNull(search),
                trimToNull(status),
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate),
                limit,
                offset
        );
        long total = inventoryTransferMapper.countByCondition(
                trimToNull(search),
                trimToNull(status),
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
        return PageResult.of(records, total, page, pageSize);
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
        insertPendingTransfer(inventoryTransfer, items, false);
        publishTransferCreated(inventoryTransfer);
    }

    @Override
    @Transactional
    public void requestFromSalesOrder(SalesTransferRequestDTO request, Long userId) {
        if (request == null || request.getSalesOrderId() == null) {
            throw new BusinessException("销售单不能为空");
        }
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("缺货调拨明细不能为空");
        }

        SalesOrder salesOrder = salesOrderMapper.selectById(request.getSalesOrderId());
        if (salesOrder == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"APPROVED".equals(salesOrder.getStatus())) {
            throw new BusinessException("只有已审核销售单可以申请库存调拨");
        }
        if ("ALL_OUT".equals(salesOrder.getOutStatus())) {
            throw new BusinessException("销售单已全部出库，无需申请调拨");
        }
        if ("APPLIED".equals(salesOrder.getTransferApplyStatus())) {
            throw new BusinessException("该销售单已申请库存调拨，等待管理员处理或仓库执行");
        }

        Map<Long, Long> targetLocationByProduct = new HashMap<>();
        Set<Long> reservedEmptyLocations = new HashSet<>();
        List<InventoryTransferItem> transferItems = new ArrayList<>();

        for (SalesTransferRequestDTO.Item requestItem : request.getItems()) {
            SalesOrderItem orderItem = validateSalesTransferItem(salesOrder, requestItem);
            Long targetLocationId = targetLocationByProduct.computeIfAbsent(
                    orderItem.getProductId(),
                    productId -> chooseTransferInLocation(productId, salesOrder.getWarehouseId(), reservedEmptyLocations)
            );
            transferItems.addAll(allocateSalesTransferItems(
                    orderItem.getProductId(),
                    requestItem.getQuantity(),
                    salesOrder.getWarehouseId(),
                    targetLocationId
            ));
        }

        InventoryTransfer transfer = new InventoryTransfer();
        transfer.setTransferNo(generateTransferNo());
        transfer.setStatus("PENDING");
        transfer.setCreateUser(userId);
        transfer.setRemark("销售单 " + salesOrder.getOrderNo() + " 缺货调拨申请，目标仓库："
                + defaultText(salesOrder.getWarehouseName(), String.valueOf(salesOrder.getWarehouseId())));

        insertPendingTransfer(transfer, transferItems, true);
        publishSalesTransferRequested(transfer, salesOrder);
    }

    private void insertPendingTransfer(InventoryTransfer inventoryTransfer,
                                       List<InventoryTransferItem> items,
                                       boolean allowPendingToLocation) {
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
            validateTransferItem(item, allowPendingToLocation);
            fillSnapshot(item);
            for (InventoryTransferItem lockedItem : lockTransferItems(item)) {
                lockedItem.setTransferId(inventoryTransfer.getId());
                inventoryTransferItemMapper.insert(lockedItem);
                inventoryReservationService.createTransferReservation(inventoryTransfer.getId(), lockedItem);
            }
        }
    }

    private SalesOrderItem validateSalesTransferItem(SalesOrder salesOrder, SalesTransferRequestDTO.Item requestItem) {
        if (requestItem == null || requestItem.getSourceItemId() == null) {
            throw new BusinessException("销售明细不能为空");
        }
        if (requestItem.getQuantity() == null || requestItem.getQuantity() <= 0) {
            throw new BusinessException("调拨申请数量必须大于0");
        }

        SalesOrderItem orderItem = salesOrderItemMapper.selectById(requestItem.getSourceItemId());
        if (orderItem == null || !salesOrder.getId().equals(orderItem.getOrderId())) {
            throw new BusinessException("销售明细不存在");
        }
        if (requestItem.getProductId() != null && !requestItem.getProductId().equals(orderItem.getProductId())) {
            throw new BusinessException("调拨商品与销售明细商品不一致");
        }
        int remainingQty = defaultZero(orderItem.getQuantity()) - defaultZero(orderItem.getShippedQty());
        if (requestItem.getQuantity() > remainingQty) {
            throw new BusinessException("调拨申请数量超过销售未出库数量");
        }
        return orderItem;
    }

    private Long chooseTransferInLocation(Long productId, Long warehouseId, Set<Long> reservedEmptyLocations) {
        List<Location> locations = locationMapper.findByWarehouseId(warehouseId);
        for (Location location : locations) {
            if (productId.equals(location.getProductId())) {
                return location.getId();
            }
        }
        for (Location location : locations) {
            if (reservedEmptyLocations.contains(location.getId())) {
                continue;
            }
            if (defaultZero(location.getStockNum()) == 0 && defaultZero(location.getLockedNum()) == 0) {
                reservedEmptyLocations.add(location.getId());
                return location.getId();
            }
        }
        return null;
    }

    private List<InventoryTransferItem> allocateSalesTransferItems(Long productId,
                                                                   Integer quantity,
                                                                   Long targetWarehouseId,
                                                                   Long targetLocationId) {
        int remaining = defaultZero(quantity);
        int availableTotal = 0;
        Map<Long, Integer> quantityByWarehouse = new LinkedHashMap<>();
        List<Inventory> inventories = inventoryMapper.findAvailableByProductExceptWarehouse(productId, targetWarehouseId);

        for (Inventory inventory : inventories) {
            int available = defaultZero(inventory.getStockNum()) - defaultZero(inventory.getLockedNum());
            if (available <= 0) {
                continue;
            }
            availableTotal += available;
            int transferQty = Math.min(remaining, available);
            quantityByWarehouse.merge(inventory.getWarehouseId(), transferQty, Integer::sum);
            remaining -= transferQty;
            if (remaining == 0) {
                break;
            }
        }

        if (remaining > 0) {
            Product product = productMapper.findById(productId);
            String productName = product == null ? String.valueOf(productId) : product.getSkuCode() + " / " + product.getProductName();
            throw new BusinessException("其他仓库可调库存不足：" + productName
                    + "，可调=" + availableTotal
                    + "，需要=" + quantity);
        }

        List<InventoryTransferItem> items = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : quantityByWarehouse.entrySet()) {
            InventoryTransferItem item = new InventoryTransferItem();
            item.setProductId(productId);
            item.setQuantity(entry.getValue());
            item.setFromWarehouseId(entry.getKey());
            item.setFromLocationId(null);
            item.setToWarehouseId(targetWarehouseId);
            item.setToLocationId(targetLocationId);
            items.add(item);
        }
        return items;
    }

    @Override
    @Transactional
    public void update(InventoryTransfer inventoryTransfer, List<InventoryTransferItem> items) {
        InventoryTransfer oldTransfer = inventoryTransferMapper.selectById(inventoryTransfer.getId());
        if (oldTransfer == null) {
            throw new BusinessException("调拨单不存在");
        }
        if (!"PENDING".equals(oldTransfer.getStatus())) {
            throw new BusinessException("只有待执行调拨单可以修改");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("调拨明细不能为空");
        }
        if (inventoryTransfer.getTransferNo() == null || inventoryTransfer.getTransferNo().isBlank()) {
            inventoryTransfer.setTransferNo(oldTransfer.getTransferNo());
        }
        inventoryTransfer.setStatus("PENDING");
        inventoryTransfer.setCreateUser(oldTransfer.getCreateUser());
        inventoryTransfer.setTotalNum(items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum());
        List<InventoryTransferItem> oldItems = inventoryTransferItemMapper.selectByTransferId(inventoryTransfer.getId());
        releaseTransferLocks(oldItems);
        inventoryTransferMapper.update(inventoryTransfer);
        inventoryTransferItemMapper.deleteByTransferId(inventoryTransfer.getId());
        for (InventoryTransferItem item : items) {
            validateTransferItem(item, false);
            fillSnapshot(item);
            for (InventoryTransferItem lockedItem : lockTransferItems(item)) {
                lockedItem.setTransferId(inventoryTransfer.getId());
                inventoryTransferItemMapper.insert(lockedItem);
                inventoryReservationService.createTransferReservation(inventoryTransfer.getId(), lockedItem);
            }
        }
    }

    @Override
    @Transactional
    public void finish(Long id, Long userId) {
        InventoryTransfer transfer = inventoryTransferMapper.selectById(id);
        if (transfer == null) {
            throw new BusinessException("调拨单不存在");
        }
        if (!"PENDING".equals(transfer.getStatus()) && !"APPROVED".equals(transfer.getStatus())) {
            throw new BusinessException("只有待执行或已审核调拨单可以执行");
        }
        if (inventoryTransferMapper.markExecuting(id) == 0) {
            throw new BusinessException("调拨单正在处理或状态已变化，请刷新后重试");
        }

        List<InventoryTransferItem> items = inventoryTransferItemMapper.selectByTransferId(id);
        if (items == null || items.isEmpty()) {
            throw new BusinessException("调拨明细不能为空");
        }
        ensureTransferReadyToFinish(items);

        for (InventoryTransferItem item : items) {
            applyTransferOut(transfer, item, userId);
            inventoryReservationService.consumeTransferReservation(item.getId());
            applyTransferIn(transfer, item, userId);
        }
        inventoryTransferMapper.finish(id, userId);
        publishTransferFinished(transfer);
    }

    private void publishTransferCreated(InventoryTransfer transfer) {
        NotificationMessage message = new NotificationMessage();
        message.setType("TRANSFER_CREATED");
        message.setTitle("新增库存调拨待执行");
        message.setContent("调拨单 " + transfer.getTransferNo() + " 已创建，待仓库专员执行，数量 " + defaultZero(transfer.getTotalNum()));
        message.setLevel("warning");
        message.setBusinessType("TRANSFER");
        message.setBusinessId(transfer.getId());
        message.setBusinessNo(transfer.getTransferNo());
        message.setRoute("/inventoryTransfer");
        message.setRoles(List.of("Warehouse Staff"));
        // 调拨创建后通知仓库角色；发布器会在事务提交后投递到角色队列。
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishSalesTransferRequested(InventoryTransfer transfer, SalesOrder salesOrder) {
        NotificationMessage message = new NotificationMessage();
        message.setType("TRANSFER_REQUESTED");
        message.setTitle("销售缺货调拨待确认");
        message.setContent("销售单 " + salesOrder.getOrderNo() + " 目标仓库库存不足，已生成调拨单 "
                + transfer.getTransferNo() + "，请确认调拨方案，数量 " + defaultZero(transfer.getTotalNum()));
        message.setLevel("warning");
        message.setBusinessType("TRANSFER");
        message.setBusinessId(transfer.getId());
        message.setBusinessNo(transfer.getTransferNo());
        message.setRoute("/inventoryTransfer");
        message.setRoles(List.of("Administrator"));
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
        message.setRoles(List.of("Administrator", "Purchasing Staff", "Sales Staff"));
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
        releaseTransferLocks(inventoryTransferItemMapper.selectByTransferId(id));
        inventoryTransferItemMapper.deleteByTransferId(id);
        inventoryTransferMapper.delete(id);
    }

    private void applyTransferOut(InventoryTransfer transfer, InventoryTransferItem item, Long userId) {
        Inventory fromInventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), item.getFromWarehouseId(), item.getFromLocationId());
        if (fromInventory == null && item.getFromLocationId() == null) {
            applyTransferOutAutoAllocate(transfer, item, userId);
            return;
        }
        if (fromInventory == null) {
            throw new BusinessException("指定调出库位库存不存在");
        }
        int beforeStock = defaultZero(fromInventory.getStockNum());
        int lockedNum = defaultZero(fromInventory.getLockedNum());
        int updated;
        if (lockedNum >= item.getQuantity()) {
            updated = inventoryMapper.consumeLockedStockById(fromInventory.getId(), item.getQuantity());
            if (updated == 0) {
                throw new BusinessException("指定调出库位锁定库存已变化，请刷新后重试");
            }
        } else {
            if (beforeStock - lockedNum < item.getQuantity()) {
                throw new BusinessException("指定调出库位可用库存不足");
            }
            updated = inventoryMapper.reduceStockById(fromInventory.getId(), item.getQuantity());
            if (updated == 0) {
                throw new BusinessException("指定调出库位可用库存不足，请刷新后重试");
            }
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

    private List<InventoryTransferItem> lockTransferItems(InventoryTransferItem item) {
        if (item.getFromLocationId() != null) {
            Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                    item.getProductId(), item.getFromWarehouseId(), item.getFromLocationId());
            if (inventory == null) {
                throw new BusinessException("指定调出库位库存不存在");
            }
            lockInventory(inventory, item.getQuantity(), "指定调出库位可用库存不足，无法锁定调拨库存");
            return List.of(item);
        }

        int remaining = item.getQuantity();
        int availableTotal = 0;
        List<InventoryTransferItem> result = new ArrayList<>();
        List<Inventory> inventories = inventoryMapper.findAvailableByProductWarehouse(
                item.getProductId(), item.getFromWarehouseId());
        for (Inventory inventory : inventories) {
            int available = defaultZero(inventory.getStockNum()) - defaultZero(inventory.getLockedNum());
            if (available <= 0) {
                continue;
            }
            availableTotal += available;
            int lockQty = Math.min(remaining, available);
            lockInventory(inventory, lockQty, "调出仓库可用库存已变化，无法锁定调拨库存");
            InventoryTransferItem lockedItem = copyTransferItem(item);
            lockedItem.setQuantity(lockQty);
            lockedItem.setFromLocationId(inventory.getLocationId());
            result.add(lockedItem);
            remaining -= lockQty;
            if (remaining == 0) {
                return result;
            }
        }

        throw new BusinessException("调出仓库可用库存不足，无法锁定调拨库存：商品ID=" + item.getProductId()
                + "，仓库ID=" + item.getFromWarehouseId()
                + "，可用=" + availableTotal
                + "，需要=" + item.getQuantity());
    }

    private InventoryTransferItem copyTransferItem(InventoryTransferItem source) {
        InventoryTransferItem item = new InventoryTransferItem();
        item.setProductId(source.getProductId());
        item.setProductName(source.getProductName());
        item.setSkuCode(source.getSkuCode());
        item.setSpec(source.getSpec());
        item.setUnit(source.getUnit());
        item.setQuantity(source.getQuantity());
        item.setFromWarehouseId(source.getFromWarehouseId());
        item.setFromLocationId(source.getFromLocationId());
        item.setToWarehouseId(source.getToWarehouseId());
        item.setToLocationId(source.getToLocationId());
        return item;
    }

    private void lockInventory(Inventory inventory, Integer quantity, String message) {
        int updated = inventoryMapper.increaseLockedById(inventory.getId(), quantity);
        if (updated == 0) {
            throw new BusinessException(message);
        }
    }

    private void releaseTransferLocks(List<InventoryTransferItem> items) {
        if (items == null) {
            return;
        }
        for (InventoryTransferItem item : items) {
            releaseTransferLock(item);
        }
    }

    private void releaseTransferLock(InventoryTransferItem item) {
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), item.getFromWarehouseId(), item.getFromLocationId());
        if (inventory == null) {
            return;
        }
        int releaseQty = Math.min(defaultZero(inventory.getLockedNum()), defaultZero(item.getQuantity()));
        if (releaseQty <= 0) {
            return;
        }
        int updated = inventoryMapper.reduceLockedById(inventory.getId(), releaseQty);
        if (updated == 0) {
            throw new BusinessException("释放调拨锁定库存失败，请刷新后重试");
        }
        inventoryReservationService.releaseTransferReservation(item.getId());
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
            Inventory locationInventory = inventoryMapper.findByWarehouseLocation(
                    item.getToWarehouseId(), item.getToLocationId());
            if (locationInventory != null) {
                if (defaultZero(locationInventory.getStockNum()) != 0 || defaultZero(locationInventory.getLockedNum()) != 0) {
                    throw new BusinessException("调入库位已被其他商品占用，请选择空库位或同商品库位");
                }
                int updated = inventoryMapper.reuseEmptyLocationInventory(
                        locationInventory.getId(), item.getProductId(), item.getQuantity());
                if (updated == 0) {
                    throw new BusinessException("调入库位库存状态已变化，请刷新后重试");
                }
            } else {
                toInventory = new Inventory();
                toInventory.setProductId(item.getProductId());
                toInventory.setWarehouseId(item.getToWarehouseId());
                toInventory.setLocationId(item.getToLocationId());
                toInventory.setStockNum(item.getQuantity());
                toInventory.setLockedNum(0);
                inventoryMapper.insert(toInventory);
            }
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

    private void ensureTransferReadyToFinish(List<InventoryTransferItem> items) {
        for (InventoryTransferItem item : items) {
            if (item.getToLocationId() == null) {
                throw new BusinessException("调拨单存在未指定调入库位的明细，请管理员先编辑调拨单选择调入库位后再执行");
            }
        }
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

    private void validateTransferItem(InventoryTransferItem item, boolean allowPendingToLocation) {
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
        if (item.getToLocationId() == null) {
            if (!allowPendingToLocation) {
                throw new BusinessException("调入库位不能为空");
            }
        } else {
            ensureTransferInLocationAllowed(item.getProductId(), item.getToWarehouseId(), item.getToLocationId());
        }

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

    private String defaultText(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String generateTransferNo() {
        return businessNoGenerator.next("TR");
    }
}

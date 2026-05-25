package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.dto.StockOutDTO;
import com.warehouse.dto.StockOutItemDTO;
import com.warehouse.entity.*;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.InventoryReservationService;
import com.warehouse.service.RedissonLockService;
import com.warehouse.service.StockOutService;
import com.warehouse.vo.StockOutItemVO;
import com.warehouse.vo.StockOutVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class StockOutServiceImpl implements StockOutService {

    private final StockOutMapper stockOutMapper;

    private final StockOutItemMapper stockOutItemMapper;

    private final InventoryMapper inventoryMapper;

    private final InventoryReservationService inventoryReservationService;

    private final InventoryFlowMapper inventoryFlowMapper;

    private final ProductMapper productMapper;

    private final WarehouseMapper warehouseMapper;

    private final LocationMapper locationMapper;

    private final CustomerMapper customerMapper;

    private final SalesOrderMapper salesOrderMapper;

    private final SalesOrderItemMapper salesOrderItemMapper;

    private final UserMapper userMapper;

    private final BusinessNotificationPublisher notificationPublisher;

    private final RedissonLockService redissonLockService;

    private final BusinessNoGenerator businessNoGenerator;

    public StockOutServiceImpl(StockOutMapper stockOutMapper, StockOutItemMapper stockOutItemMapper, InventoryMapper inventoryMapper, InventoryReservationService inventoryReservationService, InventoryFlowMapper inventoryFlowMapper, ProductMapper productMapper, WarehouseMapper warehouseMapper, LocationMapper locationMapper, CustomerMapper customerMapper, SalesOrderMapper salesOrderMapper, SalesOrderItemMapper salesOrderItemMapper, UserMapper userMapper, BusinessNotificationPublisher notificationPublisher, RedissonLockService redissonLockService, BusinessNoGenerator businessNoGenerator) {
        this.stockOutMapper = stockOutMapper;
        this.stockOutItemMapper = stockOutItemMapper;
        this.inventoryMapper = inventoryMapper;
        this.inventoryReservationService = inventoryReservationService;
        this.inventoryFlowMapper = inventoryFlowMapper;
        this.productMapper = productMapper;
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
        this.customerMapper = customerMapper;
        this.salesOrderMapper = salesOrderMapper;
        this.salesOrderItemMapper = salesOrderItemMapper;
        this.userMapper = userMapper;
        this.notificationPublisher = notificationPublisher;
        this.redissonLockService = redissonLockService;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public void createStockOut(StockOutDTO stockOutDTO, Long userId) {
        redissonLockService.executeInTransaction(buildStockOutCreateLockKey(stockOutDTO), () -> createStockOutLocked(stockOutDTO, userId));
    }

    private void createStockOutLocked(StockOutDTO stockOutDTO, Long userId) {
        validateCreateBasics(stockOutDTO);
        String sourceType = stockOutDTO.getSourceType();
        if (sourceType == null || sourceType.isBlank()) {
            sourceType = stockOutDTO.getSourceId() == null ? "OTHER" : "SALES";
        }

        SalesOrder salesOrder = null;
        if ("SALES".equals(sourceType)) {
            salesOrder = validateSalesSource(stockOutDTO);
            stockOutDTO.setWarehouseId(salesOrder.getWarehouseId());
            stockOutDTO.setCustomerId(salesOrder.getCustomerId());
        }
        validateWarehouseAndCustomer(stockOutDTO);

        int totalNum = 0;
        for (StockOutItemDTO itemDTO : stockOutDTO.getItems()) {
            totalNum += itemDTO.getQuantity() == null ? 0 : itemDTO.getQuantity();
        }

        StockOut stockOut = new StockOut();
        stockOut.setOutNo(generateOutNo());
        stockOut.setSourceType(sourceType);
        stockOut.setSourceId(stockOutDTO.getSourceId());
        stockOut.setSourceNo(salesOrder == null ? null : salesOrder.getOrderNo());
        stockOut.setWarehouseId(stockOutDTO.getWarehouseId());
        stockOut.setCustomerId(stockOutDTO.getCustomerId());
        stockOut.setCustomer(stockOutDTO.getCustomer());
        stockOut.setTotalNum(totalNum);
        stockOut.setStatus("NEW");
        stockOut.setRemark(stockOutDTO.getRemark());
        stockOut.setCreateUser(userId);
        stockOutMapper.insert(stockOut);

        for (StockOutItemDTO itemDTO : stockOutDTO.getItems()) {
            Product product = validateStockOutItem(stockOutDTO.getWarehouseId(), itemDTO);
            if (salesOrder != null) {
                validateSalesItem(salesOrder, itemDTO);
            }

            List<StockOutItem> lockedItems = lockStockOutItems(stockOut, itemDTO, product);
            for (StockOutItem item : lockedItems) {
                stockOutItemMapper.insert(item);
                inventoryReservationService.createStockOutReservation(stockOut.getId(), item, stockOut.getWarehouseId());
            }
        }

        if (salesOrder != null) {
            int updated = salesOrderMapper.markOutApplied(salesOrder.getId(), userId);
            if (updated == 0) {
                throw new BusinessException("该销售单已申请出库，不能重复申请");
            }
        }
        publishStockOutCreated(stockOut);
    }

    @Override
    public List<StockOutVO> getStockOutList(String search,
                                            String status,
                                            String sourceType,
                                            Long warehouseId,
                                            Long customerId,
                                            String startDate,
                                            String endDate) {
        List<StockOut> stockOuts;
        if (isBlank(search)
                && isBlank(status)
                && isBlank(sourceType)
                && warehouseId == null
                && customerId == null
                && isBlank(startDate)
                && isBlank(endDate)) {
            stockOuts = stockOutMapper.findAll();
        } else {
            stockOuts = stockOutMapper.findByCondition(
                    trimToNull(search),
                    trimToNull(status),
                    trimToNull(sourceType),
                    warehouseId,
                    customerId,
                    trimToNull(startDate),
                    trimToNull(endDate)
            );
        }
        List<StockOutVO> result = new ArrayList<>();
        for (StockOut stockOut : stockOuts) {
            result.add(convertToVO(stockOut));
        }
        return result;
    }

    @Override
    public PageResult<StockOutVO> getStockOutPage(String search,
                                                  String status,
                                                  String sourceType,
                                                  Long warehouseId,
                                                  Long customerId,
                                                  String startDate,
                                                  String endDate,
                                                  Integer page,
                                                  Integer pageSize) {
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<StockOut> stockOuts = stockOutMapper.findPage(
                trimToNull(search),
                trimToNull(status),
                trimToNull(sourceType),
                warehouseId,
                customerId,
                trimToNull(startDate),
                trimToNull(endDate),
                limit,
                offset
        );
        long total = stockOutMapper.countByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(sourceType),
                warehouseId,
                customerId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
        List<StockOutVO> result = new ArrayList<>();
        for (StockOut stockOut : stockOuts) {
            result.add(convertToVO(stockOut));
        }
        return PageResult.of(result, total, page, pageSize);
    }

    @Override
    public void confirmStockOut(Long id, Long userId) {
        redissonLockService.executeInTransaction(buildStockOutConfirmLockKey(id), () -> confirmStockOutLocked(id, userId));
    }

    private void confirmStockOutLocked(Long id, Long userId) {
        StockOut stockOut = stockOutMapper.findById(id);
        if (stockOut == null) {
            throw new BusinessException("出库单不存在");
        }
        if (!"NEW".equals(stockOut.getStatus()) && !"APPROVED".equals(stockOut.getStatus())) {
            throw new BusinessException("只有新建或已审核的出库单可以确认出库");
        }
        if (stockOutMapper.markConfirming(id) == 0) {
            throw new BusinessException("出库单正在处理或状态已变化，请刷新后重试");
        }

        List<StockOutItem> items = stockOutItemMapper.findByStockOutId(id);
        if (items == null || items.isEmpty()) {
            throw new BusinessException("出库明细不能为空");
        }

        for (StockOutItem item : items) {
            applyStockOut(stockOut, item, userId);
            inventoryReservationService.consumeStockOutReservation(item.getId());
            if ("SALES".equals(stockOut.getSourceType()) && item.getSourceItemId() != null) {
                int updated = salesOrderItemMapper.increaseShippedQty(item.getSourceItemId(), item.getQuantity());
                if (updated == 0) {
                    throw new BusinessException("出库数量超过销售未出库数量");
                }
            }
        }

        if ("SALES".equals(stockOut.getSourceType()) && stockOut.getSourceId() != null) {
            refreshSalesOutStatus(stockOut.getSourceId());
        }
        stockOutMapper.updateApproved(id, "DONE", userId);
        publishStockOutConfirmed(stockOut);
        publishLowStockWarnings(items);
    }

    private void publishStockOutConfirmed(StockOut stockOut) {
        NotificationMessage message = new NotificationMessage();
        message.setType("STOCK_OUT_CONFIRMED");
        message.setTitle("有商品出库");
        message.setContent("出库单 " + stockOut.getOutNo() + " 已确认出库，出库数量 " + defaultZero(stockOut.getTotalNum()));
        message.setBusinessType("STOCK_OUT");
        message.setBusinessId(stockOut.getId());
        message.setBusinessNo(stockOut.getOutNo());
        message.setWarehouseId(stockOut.getWarehouseId());
        message.setRoute("/stockOutApproval");
        message.setRoles(List.of("Administrator", "Purchasing Staff", "Sales Staff"));
        // 出库扣减和销售单状态刷新完成后再通知。
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishStockOutCreated(StockOut stockOut) {
        NotificationMessage message = new NotificationMessage();
        message.setType("STOCK_OUT_CREATED");
        message.setTitle("新增出库待确认");
        message.setContent("出库单 " + stockOut.getOutNo() + " 已申请，待仓库专员确认，数量 " + defaultZero(stockOut.getTotalNum()));
        message.setLevel("warning");
        message.setBusinessType("STOCK_OUT");
        message.setBusinessId(stockOut.getId());
        message.setBusinessNo(stockOut.getOutNo());
        message.setWarehouseId(stockOut.getWarehouseId());
        message.setRoute("/stockOutApproval");
        message.setRoles(List.of("Warehouse Staff"));
        // 发起出库申请后通知仓库专员处理；发布器会在事务提交后按角色拆分到 RabbitMQ 队列。
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishLowStockWarnings(List<StockOutItem> items) {
        Set<Long> checkedProductIds = new HashSet<>();
        for (StockOutItem item : items) {
            if (!checkedProductIds.add(item.getProductId())) {
                continue;
            }
            Product product = productMapper.findById(item.getProductId());
            if (product == null || product.getSafeStock() == null || product.getSafeStock() <= 0) {
                continue;
            }
            int availableTotal = inventoryMapper.findAll(item.getProductId(), null).stream()
                    .mapToInt(inventory -> defaultZero(inventory.getStockNum()) - defaultZero(inventory.getLockedNum()))
                    .sum();
            if (availableTotal >= product.getSafeStock()) {
                continue;
            }

            NotificationMessage message = new NotificationMessage();
            message.setType("LOW_STOCK");
            message.setTitle("库存不足补货提醒");
            message.setContent("商品 " + product.getSkuCode() + " / " + product.getProductName()
                    + " 当前可用库存 " + availableTotal + "，低于安全库存 " + product.getSafeStock() + "，请及时补货");
            message.setLevel("warning");
            message.setBusinessType("INVENTORY");
            message.setBusinessId(product.getId());
            message.setBusinessNo(product.getSkuCode());
            message.setRoute("/purchase");
            message.setRoles(List.of("Purchasing Staff"));
            notificationPublisher.publishAfterCommit(message);
        }
    }

    private void applyStockOut(StockOut stockOut, StockOutItem item, Long userId) {
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), stockOut.getWarehouseId(), item.getLocationId());
        if (inventory == null && item.getLocationId() == null) {
            applyStockOutAutoAllocate(stockOut, item, userId);
            return;
        }
        if (inventory == null) {
            throw new BusinessException("指定库位库存不存在：商品ID=" + item.getProductId()
                    + "，仓库ID=" + stockOut.getWarehouseId()
                    + "，库位ID=" + item.getLocationId());
        }
        int beforeStock = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
        int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
        int updated;
        if (lockedNum >= item.getQuantity()) {
            updated = inventoryMapper.consumeLockedStockById(inventory.getId(), item.getQuantity());
            if (updated == 0) {
                throw new BusinessException("指定库位锁定库存已变化，请刷新后重试");
            }
        } else {
            if (beforeStock - lockedNum < item.getQuantity()) {
                throw new BusinessException("指定库位可用库存不足：商品ID=" + item.getProductId()
                        + "，库位ID=" + item.getLocationId()
                        + "，可用=" + (beforeStock - lockedNum)
                        + "，需要=" + item.getQuantity());
            }
            updated = inventoryMapper.reduceStockById(inventory.getId(), item.getQuantity());
            if (updated == 0) {
                throw new BusinessException("指定库位可用库存不足，请刷新后重试");
            }
        }
        writeStockOutFlow(stockOut, item, inventory.getLocationId(), -item.getQuantity(),
                beforeStock, beforeStock - item.getQuantity(), userId);
    }

    private List<StockOutItem> lockStockOutItems(StockOut stockOut, StockOutItemDTO itemDTO, Product product) {
        if (itemDTO.getLocationId() != null) {
            Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                    itemDTO.getProductId(), stockOut.getWarehouseId(), itemDTO.getLocationId());
            if (inventory == null) {
                throw new BusinessException("指定库位库存不存在：商品ID=" + itemDTO.getProductId()
                        + "，库位ID=" + itemDTO.getLocationId());
            }
            lockInventory(inventory, itemDTO.getQuantity(), "指定库位可用库存不足，无法申请出库");
            return List.of(buildStockOutItem(stockOut, itemDTO, product, itemDTO.getQuantity(), itemDTO.getLocationId()));
        }

        int remaining = itemDTO.getQuantity();
        int availableTotal = 0;
        List<StockOutItem> result = new ArrayList<>();
        List<Inventory> inventories = inventoryMapper.findAvailableByProductWarehouse(
                itemDTO.getProductId(), stockOut.getWarehouseId());
        for (Inventory inventory : inventories) {
            int beforeStock = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
            int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
            int available = beforeStock - lockedNum;
            if (available <= 0) {
                continue;
            }
            availableTotal += available;
            int lockQty = Math.min(remaining, available);
            lockInventory(inventory, lockQty, "仓库可用库存已变化，无法申请出库");
            result.add(buildStockOutItem(stockOut, itemDTO, product, lockQty, inventory.getLocationId()));
            remaining -= lockQty;
            if (remaining == 0) {
                return result;
            }
        }

        throw new BusinessException("仓库可用库存不足，无法申请出库：商品ID=" + itemDTO.getProductId()
                + "，仓库ID=" + stockOut.getWarehouseId()
                + "，可用=" + availableTotal
                + "，需要=" + itemDTO.getQuantity());
    }

    private StockOutItem buildStockOutItem(StockOut stockOut,
                                           StockOutItemDTO itemDTO,
                                           Product product,
                                           Integer quantity,
                                           Long locationId) {
        StockOutItem item = new StockOutItem();
        item.setStockOutId(stockOut.getId());
        item.setSourceItemId(itemDTO.getSourceItemId());
        item.setProductId(itemDTO.getProductId());
        item.setProductName(product.getProductName());
        item.setSkuCode(product.getSkuCode());
        item.setSpec(product.getSpec());
        item.setUnit(product.getUnit());
        item.setQuantity(quantity);
        item.setLocationId(locationId);
        return item;
    }

    private void lockInventory(Inventory inventory, Integer quantity, String message) {
        int updated = inventoryMapper.increaseLockedById(inventory.getId(), quantity);
        if (updated == 0) {
            throw new BusinessException(message);
        }
    }

    private void applyStockOutAutoAllocate(StockOut stockOut, StockOutItem item, Long userId) {
        int remaining = item.getQuantity();
        int availableTotal = 0;
        List<Inventory> inventories = inventoryMapper.findAvailableByProductWarehouse(
                item.getProductId(), stockOut.getWarehouseId());

        for (Inventory inventory : inventories) {
            int beforeStock = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
            int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
            int available = beforeStock - lockedNum;
            if (available <= 0) {
                continue;
            }
            availableTotal += available;
            int deductQty = Math.min(remaining, available);
            int updated = inventoryMapper.reduceStockById(inventory.getId(), deductQty);
            if (updated == 0) {
                throw new BusinessException("仓库可用库存已变化，请刷新后重试");
            }
            writeStockOutFlow(stockOut, item, inventory.getLocationId(), -deductQty,
                    beforeStock, beforeStock - deductQty, userId);
            remaining -= deductQty;
            if (remaining == 0) {
                return;
            }
        }

        throw new BusinessException("仓库可用库存不足：商品ID=" + item.getProductId()
                + "，仓库ID=" + stockOut.getWarehouseId()
                + "，可用=" + availableTotal
                + "，需要=" + item.getQuantity());
    }

    private void writeStockOutFlow(StockOut stockOut, StockOutItem item, Long locationId, Integer changeNum,
                                   Integer beforeStock, Integer afterStock, Long userId) {
        InventoryFlow flow = new InventoryFlow();
        flow.setBizType("SALES".equals(stockOut.getSourceType()) ? "SALE_OUT" : "OTHER_OUT");
        flow.setBizId(stockOut.getId());
        flow.setSourceNo(stockOut.getOutNo());
        flow.setBizItemId(item.getId());
        flow.setProductId(item.getProductId());
        flow.setWarehouseId(stockOut.getWarehouseId());
        flow.setLocationId(locationId);
        flow.setChangeNum(changeNum);
        flow.setBeforeStock(beforeStock);
        flow.setAfterStock(afterStock);
        flow.setOperatorId(userId);
        flow.setRemark("出库确认");
        inventoryFlowMapper.insert(flow);
    }

    private void refreshSalesOutStatus(Long salesOrderId) {
        List<SalesOrderItem> orderItems = salesOrderItemMapper.selectByOrderId(salesOrderId);
        boolean hasShipped = false;
        boolean allShipped = true;
        for (SalesOrderItem item : orderItems) {
            int shipped = item.getShippedQty() == null ? 0 : item.getShippedQty();
            hasShipped = hasShipped || shipped > 0;
            allShipped = allShipped && shipped >= item.getQuantity();
        }
        String outStatus = allShipped ? "ALL_OUT" : (hasShipped ? "PART_OUT" : "NOT_OUT");
        salesOrderMapper.updateOutStatus(salesOrderId, outStatus);
    }

    private String buildStockOutCreateLockKey(StockOutDTO stockOutDTO) {
        if (stockOutDTO == null) {
            return "stock-out:create:empty";
        }
        String sourceType = stockOutDTO.getSourceType();
        if (sourceType == null || sourceType.isBlank()) {
            sourceType = stockOutDTO.getSourceId() == null ? "OTHER" : "SALES";
        }
        if (stockOutDTO.getSourceId() != null) {
            return "stock-out:create:source:" + sourceType + ":" + stockOutDTO.getSourceId();
        }
        return "stock-out:create:warehouse:" + keyPart(stockOutDTO.getWarehouseId());
    }

    private String buildStockOutConfirmLockKey(Long id) {
        return "stock-out:confirm:" + keyPart(id);
    }

    private String keyPart(Object value) {
        return value == null ? "none" : value.toString();
    }

    private void validateCreateBasics(StockOutDTO stockOutDTO) {
        if (stockOutDTO == null) {
            throw new BusinessException("出库单不能为空");
        }
        if (stockOutDTO.getItems() == null || stockOutDTO.getItems().isEmpty()) {
            throw new BusinessException("出库明细不能为空");
        }
    }

    private void validateWarehouseAndCustomer(StockOutDTO stockOutDTO) {
        if (stockOutDTO.getWarehouseId() == null || warehouseMapper.findById(stockOutDTO.getWarehouseId()) == null) {
            throw new BusinessException("仓库不存在");
        }
        if (stockOutDTO.getCustomerId() != null && customerMapper.selectById(stockOutDTO.getCustomerId()) == null) {
            throw new BusinessException("客户不存在");
        }
    }

    private SalesOrder validateSalesSource(StockOutDTO stockOutDTO) {
        if (stockOutDTO.getSourceId() == null) {
            throw new BusinessException("销售出库必须关联销售单");
        }
        SalesOrder salesOrder = salesOrderMapper.selectById(stockOutDTO.getSourceId());
        if (salesOrder == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"APPROVED".equals(salesOrder.getStatus())) {
            throw new BusinessException("只有已审核销售单可以出库");
        }
        if ("ALL_OUT".equals(salesOrder.getOutStatus())) {
            throw new BusinessException("销售单已全部出库");
        }
        if ("APPLIED".equals(salesOrder.getApplyOutStatus())) {
            throw new BusinessException("该销售单已申请出库，不能重复申请");
        }
        return salesOrder;
    }

    private Product validateStockOutItem(Long warehouseId, StockOutItemDTO itemDTO) {
        if (itemDTO.getQuantity() == null || itemDTO.getQuantity() <= 0) {
            throw new BusinessException("出库数量必须大于 0");
        }
        Product product = productMapper.findById(itemDTO.getProductId());
        if (product == null) {
            throw new BusinessException("商品不存在");
        }
        if (itemDTO.getLocationId() != null) {
            Location location = locationMapper.findById(itemDTO.getLocationId());
            if (location == null || !warehouseId.equals(location.getWarehouseId())) {
                throw new BusinessException("库位不属于当前仓库");
            }
        }
        return product;
    }

    private void validateSalesItem(SalesOrder salesOrder, StockOutItemDTO itemDTO) {
        if (itemDTO.getSourceItemId() == null) {
            throw new BusinessException("销售出库明细必须关联销售明细");
        }
        SalesOrderItem orderItem = salesOrderItemMapper.selectById(itemDTO.getSourceItemId());
        if (orderItem == null || !salesOrder.getId().equals(orderItem.getOrderId())) {
            throw new BusinessException("销售明细不存在");
        }
        if (!itemDTO.getProductId().equals(orderItem.getProductId())) {
            throw new BusinessException("出库商品与销售明细商品不一致");
        }
        int shipped = orderItem.getShippedQty() == null ? 0 : orderItem.getShippedQty();
        if (shipped + itemDTO.getQuantity() > orderItem.getQuantity()) {
            throw new BusinessException("出库数量超过销售未出库数量");
        }
    }

    private String generateOutNo() {
        return businessNoGenerator.next("OUT");
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private int defaultZero(Integer value) {
        return value == null ? 0 : value;
    }

    private StockOutVO convertToVO(StockOut stockOut) {
        StockOutVO vo = new StockOutVO();
        vo.setId(stockOut.getId());
        vo.setOutNo(stockOut.getOutNo());
        vo.setSourceType(stockOut.getSourceType());
        vo.setSourceId(stockOut.getSourceId());
        vo.setWarehouseId(stockOut.getWarehouseId());
        vo.setCustomerId(stockOut.getCustomerId());
        vo.setTotalNum(stockOut.getTotalNum());
        vo.setStatus(stockOut.getStatus());
        vo.setRemark(stockOut.getRemark());
        vo.setCreateUser(stockOut.getCreateUser());
        vo.setApproveUser(stockOut.getApproveUser());
        vo.setApproveTime(stockOut.getApproveTime());
        vo.setCreateTime(stockOut.getCreateTime());

        Warehouse warehouse = warehouseMapper.findById(stockOut.getWarehouseId());
        if (warehouse != null) {
            vo.setWarehouseName(warehouse.getWarehouseName());
        }
        if (stockOut.getCustomerId() != null) {
            Customer customer = customerMapper.selectById(stockOut.getCustomerId());
            if (customer != null) {
                vo.setCustomer(customer.getCustomerName());
            }
        } else {
            vo.setCustomer(stockOut.getCustomer());
        }
        User user = userMapper.findById(stockOut.getCreateUser());
        if (user != null) {
            vo.setCreateUserName(user.getRealName());
        }

        List<StockOutItem> items = stockOutItemMapper.findByStockOutId(stockOut.getId());
        List<StockOutItemVO> itemVOs = new ArrayList<>();
        for (StockOutItem item : items) {
            StockOutItemVO itemVO = new StockOutItemVO();
            itemVO.setId(item.getId());
            itemVO.setSourceItemId(item.getSourceItemId());
            itemVO.setProductId(item.getProductId());
            itemVO.setProductName(item.getProductName());
            itemVO.setSkuCode(item.getSkuCode());
            itemVO.setSpec(item.getSpec());
            itemVO.setUnit(item.getUnit());
            itemVO.setQuantity(item.getQuantity());
            itemVO.setLocationId(item.getLocationId());
            if (item.getLocationId() != null) {
                Location location = locationMapper.findById(item.getLocationId());
                if (location != null) {
                    itemVO.setLocationCode(location.getLocationCode());
                }
            }
            itemVOs.add(itemVO);
        }
        vo.setItems(itemVOs);
        return vo;
    }

    @Override
    public int getTodayOutStock() {
        return stockOutMapper.getTodayOutStock();
    }
}

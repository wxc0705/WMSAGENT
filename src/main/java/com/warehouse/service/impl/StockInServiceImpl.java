package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.dto.StockInDTO;
import com.warehouse.dto.StockInItemDTO;
import com.warehouse.entity.*;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.RedissonLockService;
import com.warehouse.service.StockInService;
import com.warehouse.vo.StockInItemVO;
import com.warehouse.vo.StockInVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class StockInServiceImpl implements StockInService {

    private final StockInMapper stockInMapper;

    private final StockInItemMapper stockInItemMapper;

    private final InventoryMapper inventoryMapper;

    private final InventoryFlowMapper inventoryFlowMapper;

    private final ProductMapper productMapper;

    private final WarehouseMapper warehouseMapper;

    private final LocationMapper locationMapper;

    private final SupplierMapper supplierMapper;

    private final PurchaseOrderMapper purchaseOrderMapper;

    private final PurchaseOrderItemMapper purchaseOrderItemMapper;

    private final UserMapper userMapper;

    private final BusinessNotificationPublisher notificationPublisher;

    private final RedissonLockService redissonLockService;

    private final BusinessNoGenerator businessNoGenerator;

    public StockInServiceImpl(StockInMapper stockInMapper, StockInItemMapper stockInItemMapper, InventoryMapper inventoryMapper, InventoryFlowMapper inventoryFlowMapper, ProductMapper productMapper, WarehouseMapper warehouseMapper, LocationMapper locationMapper, SupplierMapper supplierMapper, PurchaseOrderMapper purchaseOrderMapper, PurchaseOrderItemMapper purchaseOrderItemMapper, UserMapper userMapper, BusinessNotificationPublisher notificationPublisher, RedissonLockService redissonLockService, BusinessNoGenerator businessNoGenerator) {
        this.stockInMapper = stockInMapper;
        this.stockInItemMapper = stockInItemMapper;
        this.inventoryMapper = inventoryMapper;
        this.inventoryFlowMapper = inventoryFlowMapper;
        this.productMapper = productMapper;
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
        this.supplierMapper = supplierMapper;
        this.purchaseOrderMapper = purchaseOrderMapper;
        this.purchaseOrderItemMapper = purchaseOrderItemMapper;
        this.userMapper = userMapper;
        this.notificationPublisher = notificationPublisher;
        this.redissonLockService = redissonLockService;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public void createStockIn(StockInDTO stockInDTO, Long userId) {
        redissonLockService.executeInTransaction(buildStockInCreateLockKey(stockInDTO), () -> createStockInLocked(stockInDTO, userId));
    }

    private void createStockInLocked(StockInDTO stockInDTO, Long userId) {
        validateCreateBasics(stockInDTO);

        String sourceType = stockInDTO.getSourceType();
        if (sourceType == null || sourceType.isBlank()) {
            sourceType = stockInDTO.getSourceId() == null ? "OTHER" : "PURCHASE";
        }

        PurchaseOrder purchaseOrder = null;
        if ("PURCHASE".equals(sourceType)) {
            purchaseOrder = validatePurchaseSource(stockInDTO);
            stockInDTO.setWarehouseId(purchaseOrder.getWarehouseId());
            stockInDTO.setSupplierId(purchaseOrder.getSupplierId());
        }
        validateWarehouseAndSupplier(stockInDTO);

        int totalNum = 0;
        for (StockInItemDTO itemDTO : stockInDTO.getItems()) {
            totalNum += itemDTO.getQuantity() == null ? 0 : itemDTO.getQuantity();
        }

        StockIn stockIn = new StockIn();
        stockIn.setInNo(generateInNo());
        stockIn.setSourceType(sourceType);
        stockIn.setSourceId(stockInDTO.getSourceId());
        stockIn.setSourceNo(purchaseOrder == null ? null : purchaseOrder.getOrderNo());
        stockIn.setWarehouseId(stockInDTO.getWarehouseId());
        stockIn.setSupplierId(stockInDTO.getSupplierId());
        stockIn.setSupplier(stockInDTO.getSupplier());
        stockIn.setTotalNum(totalNum);
        stockIn.setStatus("NEW");
        stockIn.setRemark(stockInDTO.getRemark());
        stockIn.setCreateUser(userId);
        stockInMapper.insert(stockIn);

        for (StockInItemDTO itemDTO : stockInDTO.getItems()) {
            Product product = validateStockInItem(stockInDTO.getWarehouseId(), itemDTO);
            if (purchaseOrder != null) {
                validatePurchaseItem(purchaseOrder, itemDTO);
            }

            StockInItem item = new StockInItem();
            item.setStockInId(stockIn.getId());
            item.setSourceItemId(itemDTO.getSourceItemId());
            item.setProductId(itemDTO.getProductId());
            item.setProductName(product.getProductName());
            item.setSkuCode(product.getSkuCode());
            item.setSpec(product.getSpec());
            item.setUnit(product.getUnit());
            item.setQuantity(itemDTO.getQuantity());
            item.setLocationId(itemDTO.getLocationId());
            stockInItemMapper.insert(item);
        }

        if (purchaseOrder != null) {
            int updated = purchaseOrderMapper.markInApplied(purchaseOrder.getId(), userId);
            if (updated == 0) {
                throw new BusinessException("该采购单已申请入库，不能重复申请");
            }
        }
        publishStockInCreated(stockIn);
    }

    @Override
    public List<StockInVO> getStockInList(String search,
                                          String status,
                                          String sourceType,
                                          Long warehouseId,
                                          Long supplierId,
                                          String startDate,
                                          String endDate) {
        List<StockIn> stockIns;
        if (isBlank(search)
                && isBlank(status)
                && isBlank(sourceType)
                && warehouseId == null
                && supplierId == null
                && isBlank(startDate)
                && isBlank(endDate)) {
            stockIns = stockInMapper.findAll();
        } else {
            stockIns = stockInMapper.findByCondition(
                    trimToNull(search),
                    trimToNull(status),
                    trimToNull(sourceType),
                    warehouseId,
                    supplierId,
                    trimToNull(startDate),
                    trimToNull(endDate)
            );
        }
        List<StockInVO> result = new ArrayList<>();
        for (StockIn stockIn : stockIns) {
            result.add(convertToVO(stockIn));
        }
        return result;
    }

    @Override
    public PageResult<StockInVO> getStockInPage(String search,
                                                String status,
                                                String sourceType,
                                                Long warehouseId,
                                                Long supplierId,
                                                String startDate,
                                                String endDate,
                                                Integer page,
                                                Integer pageSize) {
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<StockIn> stockIns = stockInMapper.findPage(
                trimToNull(search),
                trimToNull(status),
                trimToNull(sourceType),
                warehouseId,
                supplierId,
                trimToNull(startDate),
                trimToNull(endDate),
                limit,
                offset
        );
        long total = stockInMapper.countByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(sourceType),
                warehouseId,
                supplierId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
        List<StockInVO> result = new ArrayList<>();
        for (StockIn stockIn : stockIns) {
            result.add(convertToVO(stockIn));
        }
        return PageResult.of(result, total, page, pageSize);
    }

    @Override
    public void confirmStockIn(Long id, Long userId) {
        redissonLockService.executeInTransaction(buildStockInConfirmLockKey(id), () -> confirmStockInLocked(id, userId));
    }

    private void confirmStockInLocked(Long id, Long userId) {
        StockIn stockIn = stockInMapper.findById(id);
        if (stockIn == null) {
            throw new BusinessException("入库单不存在");
        }
        if (!"NEW".equals(stockIn.getStatus()) && !"APPROVED".equals(stockIn.getStatus())) {
            throw new BusinessException("只有新建或已审核的入库单可以确认入库");
        }
        if (stockInMapper.markConfirming(id) == 0) {
            throw new BusinessException("入库单正在处理或状态已变化，请刷新后重试");
        }

        List<StockInItem> items = stockInItemMapper.findByStockInId(id);
        if (items == null || items.isEmpty()) {
            throw new BusinessException("入库明细不能为空");
        }

        for (StockInItem item : items) {
            applyStockIn(stockIn, item, userId);
            if ("PURCHASE".equals(stockIn.getSourceType()) && item.getSourceItemId() != null) {
                int updated = purchaseOrderItemMapper.increaseReceivedQty(item.getSourceItemId(), item.getQuantity());
                if (updated == 0) {
                    throw new BusinessException("入库数量超过采购未入库数量");
                }
            }
        }

        if ("PURCHASE".equals(stockIn.getSourceType()) && stockIn.getSourceId() != null) {
            refreshPurchaseInStatus(stockIn.getSourceId());
        }
        stockInMapper.updateApproved(id, "DONE", userId);
        publishStockInConfirmed(stockIn);
    }

    private void publishStockInConfirmed(StockIn stockIn) {
        NotificationMessage message = new NotificationMessage();
        message.setType("STOCK_IN_CONFIRMED");
        message.setTitle("有新商品入库");
        message.setContent("入库单 " + stockIn.getInNo() + " 已确认入库，新入库数量 " + defaultZero(stockIn.getTotalNum()));
        message.setBusinessType("STOCK_IN");
        message.setBusinessId(stockIn.getId());
        message.setBusinessNo(stockIn.getInNo());
        message.setWarehouseId(stockIn.getWarehouseId());
        message.setRoute("/stockInApproval");
        message.setRoles(List.of("Administrator", "Purchasing Staff", "Sales Staff"));
        // 库存已经写入后再通知，避免用户看到完成通知但库存还没落库。
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishStockInCreated(StockIn stockIn) {
        NotificationMessage message = new NotificationMessage();
        message.setType("STOCK_IN_CREATED");
        message.setTitle("新增入库待确认");
        message.setContent("入库单 " + stockIn.getInNo() + " 已申请，待仓库专员确认，数量 " + defaultZero(stockIn.getTotalNum()));
        message.setLevel("warning");
        message.setBusinessType("STOCK_IN");
        message.setBusinessId(stockIn.getId());
        message.setBusinessNo(stockIn.getInNo());
        message.setWarehouseId(stockIn.getWarehouseId());
        message.setRoute("/stockInApproval");
        message.setRoles(List.of("Warehouse Staff"));
        // 发起入库申请后通知仓库专员处理；发布器会在事务提交后按角色拆分到 RabbitMQ 队列。
        notificationPublisher.publishAfterCommit(message);
    }

    private void applyStockIn(StockIn stockIn, StockInItem item, Long userId) {
        ensureLocationAvailableForProduct(stockIn.getWarehouseId(), item.getLocationId(), item.getProductId());
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), stockIn.getWarehouseId(), item.getLocationId());
        int beforeStock = 0;
        int afterStock;
        if (inventory == null) {
            Inventory locationInventory = inventoryMapper.findByWarehouseLocation(stockIn.getWarehouseId(), item.getLocationId());
            if (locationInventory != null) {
                if (defaultZero(locationInventory.getStockNum()) != 0 || defaultZero(locationInventory.getLockedNum()) != 0) {
                    throw new BusinessException("入库库位已被其他商品占用，请选择空库位或同商品库位");
                }
                int updated = inventoryMapper.reuseEmptyLocationInventory(
                        locationInventory.getId(), item.getProductId(), item.getQuantity());
                if (updated == 0) {
                    throw new BusinessException("入库库位库存状态已变化，请刷新后重试");
                }
            } else {
                inventory = new Inventory();
                inventory.setProductId(item.getProductId());
                inventory.setWarehouseId(stockIn.getWarehouseId());
                inventory.setLocationId(item.getLocationId());
                inventory.setStockNum(item.getQuantity());
                inventory.setLockedNum(0);
                inventoryMapper.insert(inventory);
            }
            afterStock = item.getQuantity();
        } else {
            beforeStock = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
            inventoryMapper.addStockById(inventory.getId(), item.getQuantity());
            afterStock = beforeStock + item.getQuantity();
        }

        InventoryFlow flow = new InventoryFlow();
        flow.setBizType("PURCHASE".equals(stockIn.getSourceType()) ? "PURCHASE_IN" : "OTHER_IN");
        flow.setBizId(stockIn.getId());
        flow.setSourceNo(stockIn.getInNo());
        flow.setBizItemId(item.getId());
        flow.setProductId(item.getProductId());
        flow.setWarehouseId(stockIn.getWarehouseId());
        flow.setLocationId(item.getLocationId());
        flow.setChangeNum(item.getQuantity());
        flow.setBeforeStock(beforeStock);
        flow.setAfterStock(afterStock);
        flow.setOperatorId(userId);
        flow.setRemark("入库确认");
        inventoryFlowMapper.insert(flow);
    }

    private void refreshPurchaseInStatus(Long purchaseOrderId) {
        List<PurchaseOrderItem> orderItems = purchaseOrderItemMapper.selectByOrderId(purchaseOrderId);
        boolean hasReceived = false;
        boolean allReceived = true;
        for (PurchaseOrderItem item : orderItems) {
            int received = item.getReceivedQty() == null ? 0 : item.getReceivedQty();
            hasReceived = hasReceived || received > 0;
            allReceived = allReceived && received >= item.getQuantity();
        }
        String inStatus = allReceived ? "ALL_IN" : (hasReceived ? "PART_IN" : "NOT_IN");
        purchaseOrderMapper.updateInStatus(purchaseOrderId, inStatus);
    }

    private void validateCreateBasics(StockInDTO stockInDTO) {
        if (stockInDTO == null) {
            throw new BusinessException("入库单不能为空");
        }
        if (stockInDTO.getItems() == null || stockInDTO.getItems().isEmpty()) {
            throw new BusinessException("入库明细不能为空");
        }
    }

    private void validateWarehouseAndSupplier(StockInDTO stockInDTO) {
        if (stockInDTO.getWarehouseId() == null || warehouseMapper.findById(stockInDTO.getWarehouseId()) == null) {
            throw new BusinessException("仓库不存在");
        }
        if (stockInDTO.getSupplierId() != null && supplierMapper.selectById(stockInDTO.getSupplierId()) == null) {
            throw new BusinessException("供应商不存在");
        }
    }

    private PurchaseOrder validatePurchaseSource(StockInDTO stockInDTO) {
        if (stockInDTO.getSourceId() == null) {
            throw new BusinessException("采购入库必须关联采购单");
        }
        PurchaseOrder purchaseOrder = purchaseOrderMapper.selectById(stockInDTO.getSourceId());
        if (purchaseOrder == null) {
            throw new BusinessException("采购单不存在");
        }
        if (!"APPROVED".equals(purchaseOrder.getStatus())) {
            throw new BusinessException("只有已审核采购单可以入库");
        }
        if ("ALL_IN".equals(purchaseOrder.getInStatus())) {
            throw new BusinessException("采购单已全部入库");
        }
        if ("APPLIED".equals(purchaseOrder.getApplyInStatus())) {
            throw new BusinessException("该采购单已申请入库，不能重复申请");
        }
        return purchaseOrder;
    }

    private String buildStockInCreateLockKey(StockInDTO stockInDTO) {
        if (stockInDTO == null) {
            return "stock-in:create:empty";
        }
        String sourceType = stockInDTO.getSourceType();
        if (sourceType == null || sourceType.isBlank()) {
            sourceType = stockInDTO.getSourceId() == null ? "OTHER" : "PURCHASE";
        }
        if (stockInDTO.getSourceId() != null) {
            return "stock-in:create:source:" + sourceType + ":" + stockInDTO.getSourceId();
        }
        return "stock-in:create:warehouse:" + keyPart(stockInDTO.getWarehouseId());
    }

    private String buildStockInConfirmLockKey(Long id) {
        return "stock-in:confirm:" + keyPart(id);
    }

    private String keyPart(Object value) {
        return value == null ? "none" : value.toString();
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private Product validateStockInItem(Long warehouseId, StockInItemDTO itemDTO) {
        if (itemDTO.getQuantity() == null || itemDTO.getQuantity() <= 0) {
            throw new BusinessException("入库数量必须大于 0");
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
            ensureLocationAvailableForProduct(warehouseId, itemDTO.getLocationId(), itemDTO.getProductId());
        }
        return product;
    }

    private void ensureLocationAvailableForProduct(Long warehouseId, Long locationId, Long productId) {
        if (locationId == null) {
            return;
        }
        Inventory occupied = inventoryMapper.findOccupiedByLocationForOtherProduct(warehouseId, locationId, productId);
        if (occupied != null) {
            throw new BusinessException("库位已被其他商品占用，需该库位库存和锁定库存清零后才能存放新商品");
        }
    }

    private void validatePurchaseItem(PurchaseOrder purchaseOrder, StockInItemDTO itemDTO) {
        if (itemDTO.getSourceItemId() == null) {
            throw new BusinessException("采购入库明细必须关联采购明细");
        }
        PurchaseOrderItem orderItem = purchaseOrderItemMapper.selectById(itemDTO.getSourceItemId());
        if (orderItem == null || !purchaseOrder.getId().equals(orderItem.getOrderId())) {
            throw new BusinessException("采购明细不存在");
        }
        if (!itemDTO.getProductId().equals(orderItem.getProductId())) {
            throw new BusinessException("入库商品与采购明细商品不一致");
        }
        int received = orderItem.getReceivedQty() == null ? 0 : orderItem.getReceivedQty();
        if (received + itemDTO.getQuantity() > orderItem.getQuantity()) {
            throw new BusinessException("入库数量超过采购未入库数量");
        }
    }

    private String generateInNo() {
        return businessNoGenerator.next("IN");
    }

    private int defaultZero(Integer value) {
        return value == null ? 0 : value;
    }

    private StockInVO convertToVO(StockIn stockIn) {
        StockInVO vo = new StockInVO();
        vo.setId(stockIn.getId());
        vo.setInNo(stockIn.getInNo());
        vo.setSourceType(stockIn.getSourceType());
        vo.setSourceId(stockIn.getSourceId());
        vo.setWarehouseId(stockIn.getWarehouseId());
        vo.setSupplierId(stockIn.getSupplierId());
        vo.setTotalNum(stockIn.getTotalNum());
        vo.setStatus(stockIn.getStatus());
        vo.setRemark(stockIn.getRemark());
        vo.setCreateUser(stockIn.getCreateUser());
        vo.setApproveUser(stockIn.getApproveUser());
        vo.setApproveTime(stockIn.getApproveTime());
        vo.setCreateTime(stockIn.getCreateTime());

        Warehouse warehouse = warehouseMapper.findById(stockIn.getWarehouseId());
        if (warehouse != null) {
            vo.setWarehouseName(warehouse.getWarehouseName());
        }
        if (stockIn.getSupplierId() != null) {
            Supplier supplier = supplierMapper.selectById(stockIn.getSupplierId());
            if (supplier != null) {
                vo.setSupplier(supplier.getSupplierName());
            }
        } else {
            vo.setSupplier(stockIn.getSupplier());
        }
        User user = userMapper.findById(stockIn.getCreateUser());
        if (user != null) {
            vo.setCreateUserName(user.getRealName());
        }

        List<StockInItem> items = stockInItemMapper.findByStockInId(stockIn.getId());
        List<StockInItemVO> itemVOs = new ArrayList<>();
        for (StockInItem item : items) {
            StockInItemVO itemVO = new StockInItemVO();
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
    public int getTodayInStock() {
        return stockInMapper.getTodayInStock();
    }
}

package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.entity.Product;
import com.warehouse.entity.PurchaseOrder;
import com.warehouse.entity.PurchaseOrderItem;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.PurchaseOrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PurchaseOrderServiceImpl implements PurchaseOrderService {

    private final PurchaseOrderMapper purchaseOrderMapper;

    private final PurchaseOrderItemMapper purchaseOrderItemMapper;

    private final ProductMapper productMapper;

    private final SupplierMapper supplierMapper;

    private final WarehouseMapper warehouseMapper;

    private final BusinessNotificationPublisher notificationPublisher;

    private final BusinessNoGenerator businessNoGenerator;

    public PurchaseOrderServiceImpl(PurchaseOrderMapper purchaseOrderMapper, PurchaseOrderItemMapper purchaseOrderItemMapper, ProductMapper productMapper, SupplierMapper supplierMapper, WarehouseMapper warehouseMapper, BusinessNotificationPublisher notificationPublisher, BusinessNoGenerator businessNoGenerator) {
        this.purchaseOrderMapper = purchaseOrderMapper;
        this.purchaseOrderItemMapper = purchaseOrderItemMapper;
        this.productMapper = productMapper;
        this.supplierMapper = supplierMapper;
        this.warehouseMapper = warehouseMapper;
        this.notificationPublisher = notificationPublisher;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public List<PurchaseOrder> list(String search,
                                    String status,
                                    String inStatus,
                                    Long supplierId,
                                    Long warehouseId,
                                    String startDate,
                                    String endDate) {
        if (isBlank(search)
                && isBlank(status)
                && isBlank(inStatus)
                && supplierId == null
                && warehouseId == null
                && isBlank(startDate)
                && isBlank(endDate)) {
            return purchaseOrderMapper.selectAll();
        }
        return purchaseOrderMapper.selectByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(inStatus),
                supplierId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
    }

    @Override
    public PageResult<PurchaseOrder> page(String search,
                                          String status,
                                          String inStatus,
                                          Long supplierId,
                                          Long warehouseId,
                                          String startDate,
                                          String endDate,
                                          Integer page,
                                          Integer pageSize) {
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<PurchaseOrder> records = purchaseOrderMapper.selectPage(
                trimToNull(search),
                trimToNull(status),
                trimToNull(inStatus),
                supplierId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate),
                limit,
                offset
        );
        long total = purchaseOrderMapper.countByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(inStatus),
                supplierId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
        return PageResult.of(records, total, page, pageSize);
    }

    @Override
    public PurchaseOrder getById(Long id) {
        return purchaseOrderMapper.selectById(id);
    }

    @Override
    public List<PurchaseOrderItem> getItemsByOrderId(Long orderId) {
        return purchaseOrderItemMapper.selectByOrderId(orderId);
    }

    @Override
    @Transactional
    public void add(PurchaseOrder purchaseOrder, List<PurchaseOrderItem> items) {
        validateOrder(purchaseOrder, items);
        if (purchaseOrder.getOrderNo() == null || purchaseOrder.getOrderNo().isBlank()) {
            purchaseOrder.setOrderNo(generateOrderNo());
        }
        if (purchaseOrder.getStatus() == null || purchaseOrder.getStatus().isBlank()) {
            purchaseOrder.setStatus("PENDING");
        }
        if (purchaseOrder.getInStatus() == null || purchaseOrder.getInStatus().isBlank()) {
            purchaseOrder.setInStatus("NOT_IN");
        }
        purchaseOrder.setTotalAmount(calculateTotal(items));
        purchaseOrder.setUpdateUser(purchaseOrder.getCreateUser());
        purchaseOrderMapper.insert(purchaseOrder);

        int sortNo = 1;
        for (PurchaseOrderItem item : items) {
            item.setOrderId(purchaseOrder.getId());
            fillItemSnapshot(item);
            item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            item.setReceivedQty(0);
            if (item.getSortNo() == null) {
                item.setSortNo(sortNo++);
            }
            purchaseOrderItemMapper.insert(item);
        }
        publishPurchaseCreated(purchaseOrder);
    }

    @Override
    @Transactional
    public void update(PurchaseOrder purchaseOrder, List<PurchaseOrderItem> items) {
        PurchaseOrder oldOrder = purchaseOrderMapper.selectById(purchaseOrder.getId());
        if (oldOrder == null) {
            throw new BusinessException("采购单不存在");
        }
        if (!"PENDING".equals(oldOrder.getStatus()) && !"REJECTED".equals(oldOrder.getStatus())) {
            throw new BusinessException("只有待审核或已驳回的采购单可以修改");
        }
        if (oldOrder.getInStatus() != null && !oldOrder.getInStatus().isBlank() && !"NOT_IN".equals(oldOrder.getInStatus())) {
            throw new BusinessException("已申请或已入库的采购单不能修改");
        }
        validateOrder(purchaseOrder, items);
        if (purchaseOrder.getOrderNo() == null || purchaseOrder.getOrderNo().isBlank()) {
            purchaseOrder.setOrderNo(oldOrder.getOrderNo());
        }
        purchaseOrder.setStatus("PENDING");
        purchaseOrder.setInStatus("NOT_IN");
        purchaseOrder.setOrderDate(oldOrder.getOrderDate());
        purchaseOrder.setCreateUser(oldOrder.getCreateUser());
        purchaseOrder.setTotalAmount(calculateTotal(items));
        purchaseOrderMapper.update(purchaseOrder);

        purchaseOrderItemMapper.deleteByOrderId(purchaseOrder.getId());
        int sortNo = 1;
        for (PurchaseOrderItem item : items) {
            item.setOrderId(purchaseOrder.getId());
            fillItemSnapshot(item);
            item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            item.setReceivedQty(0);
            item.setSortNo(sortNo++);
            purchaseOrderItemMapper.insert(item);
        }
    }

    @Override
    @Transactional
    public void audit(Long id, String status, Long auditUser, String auditRemark) {
        PurchaseOrder order = purchaseOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("采购单不存在");
        }
        if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessException("只有待审核采购单可以审核");
        }
        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            throw new BusinessException("审核状态只能是 APPROVED 或 REJECTED");
        }
        purchaseOrderMapper.audit(id, status, auditUser, auditRemark);
        publishPurchaseAudited(order, status);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        PurchaseOrder order = purchaseOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("采购单不存在");
        }
        if (!"PENDING".equals(order.getStatus()) && !"REJECTED".equals(order.getStatus()) && !"CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("已审核或已入库的采购单不能删除");
        }
        purchaseOrderMapper.delete(id);
    }

    private void validateOrder(PurchaseOrder purchaseOrder, List<PurchaseOrderItem> items) {
        if (purchaseOrder == null) {
            throw new BusinessException("采购单不能为空");
        }
        if (purchaseOrder.getSupplierId() == null || supplierMapper.selectById(purchaseOrder.getSupplierId()) == null) {
            throw new BusinessException("供应商不存在");
        }
        if (purchaseOrder.getWarehouseId() == null || warehouseMapper.findById(purchaseOrder.getWarehouseId()) == null) {
            throw new BusinessException("目标仓库不存在");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("采购明细不能为空");
        }
        for (PurchaseOrderItem item : items) {
            if (item.getProductId() == null || productMapper.findById(item.getProductId()) == null) {
                throw new BusinessException("商品不存在");
            }
            if (item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new BusinessException("采购数量必须大于 0");
            }
            if (item.getUnitPrice() == null || item.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("采购单价不能小于 0");
            }
        }
    }

    private void fillItemSnapshot(PurchaseOrderItem item) {
        Product product = productMapper.findById(item.getProductId());
        item.setProductName(product.getProductName());
        item.setSkuCode(product.getSkuCode());
        item.setSpec(product.getSpec());
        item.setUnit(product.getUnit());
    }

    private BigDecimal calculateTotal(List<PurchaseOrderItem> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseOrderItem item : items) {
            total = total.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total;
    }

    private String generateOrderNo() {
        return businessNoGenerator.next("PO");
    }

    private void publishPurchaseCreated(PurchaseOrder order) {
        NotificationMessage message = new NotificationMessage();
        message.setType("PURCHASE_CREATED");
        message.setTitle("\u91c7\u8d2d\u5355\u5f85\u5ba1\u6838");
        message.setContent("\u91c7\u8d2d\u5355 " + order.getOrderNo() + " \u5df2\u63d0\u4ea4\uff0c\u5f85\u7ba1\u7406\u5458\u5ba1\u6838");
        message.setLevel("warning");
        message.setBusinessType("PURCHASE");
        message.setBusinessId(order.getId());
        message.setBusinessNo(order.getOrderNo());
        message.setWarehouseId(order.getWarehouseId());
        message.setRoute("/purchase");
        message.setRoles(List.of("Administrator"));
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishPurchaseAudited(PurchaseOrder order, String status) {
        NotificationMessage message = new NotificationMessage();
        message.setType("APPROVED".equals(status) ? "PURCHASE_APPROVED" : "PURCHASE_REJECTED");
        message.setTitle("APPROVED".equals(status) ? "\u91c7\u8d2d\u5355\u5df2\u5ba1\u6838\u901a\u8fc7" : "\u91c7\u8d2d\u5355\u5df2\u9a73\u56de");
        message.setContent("\u91c7\u8d2d\u5355 " + order.getOrderNo()
                + ("APPROVED".equals(status) ? " \u5df2\u901a\u8fc7\uff0c\u8bf7\u8ddf\u8fdb\u5165\u5e93\u5904\u7406" : " \u5df2\u9a73\u56de\uff0c\u8bf7\u4fee\u6539\u540e\u91cd\u65b0\u63d0\u4ea4"));
        message.setLevel("APPROVED".equals(status) ? "success" : "error");
        message.setBusinessType("PURCHASE");
        message.setBusinessId(order.getId());
        message.setBusinessNo(order.getOrderNo());
        message.setWarehouseId(order.getWarehouseId());
        message.setRoute("/purchase");
        message.setRoles("APPROVED".equals(status)
                ? List.of("Warehouse Staff", "Purchasing Staff")
                : List.of("Purchasing Staff"));
        notificationPublisher.publishAfterCommit(message);
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.entity.Inventory;
import com.warehouse.entity.Location;
import com.warehouse.entity.Product;
import com.warehouse.entity.Warehouse;
import com.warehouse.mapper.InventoryMapper;
import com.warehouse.mapper.LocationMapper;
import com.warehouse.mapper.ProductMapper;
import com.warehouse.mapper.WarehouseMapper;
import com.warehouse.service.InventoryService;
import com.warehouse.vo.InventoryVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class InventoryServiceImpl implements InventoryService {

    private static final DateTimeFormatter MINUTE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final InventoryMapper inventoryMapper;

    private final ProductMapper productMapper;

    private final WarehouseMapper warehouseMapper;

    private final LocationMapper locationMapper;

    public InventoryServiceImpl(InventoryMapper inventoryMapper, ProductMapper productMapper, WarehouseMapper warehouseMapper, LocationMapper locationMapper) {
        this.inventoryMapper = inventoryMapper;
        this.productMapper = productMapper;
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
    }

    @Override
    public List<InventoryVO> getInventoryList(Long productId, Long warehouseId, String search) {
        List<Inventory> inventories = inventoryMapper.findByCondition(productId, warehouseId, normalizeSearch(search));
        return convertToVOs(inventories);
    }

    @Override
    public PageResult<InventoryVO> getInventoryPage(Long productId, Long warehouseId, String search, Integer page, Integer pageSize) {
        String normalizedSearch = normalizeSearch(search);
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<Inventory> inventories = inventoryMapper.findPage(productId, warehouseId, normalizedSearch, limit, offset);
        long total = inventoryMapper.countByCondition(productId, warehouseId, normalizedSearch);
        return PageResult.of(convertToVOs(inventories), total, page, pageSize);
    }

    @Override
    public InventoryVO getInventoryById(Long id) {
        Inventory inventory = inventoryMapper.findById(id);
        if (inventory == null) {
            throw new BusinessException("库存不存在");
        }
        return convertToVO(inventory);
    }

    @Override
    @Transactional
    public void addInventory(Inventory inventory) {
        validateInventory(inventory, false);
        Inventory existInventory = inventoryMapper.findByProductWarehouseLocation(
                inventory.getProductId(), inventory.getWarehouseId(), inventory.getLocationId());
        if (existInventory != null) {
            throw new BusinessException("同商品、仓库、库位的库存记录已存在");
        }
        ensureLocationAvailableForProduct(inventory.getWarehouseId(), inventory.getLocationId(), inventory.getProductId());
        inventory.setLockedNum(inventory.getLockedNum() == null ? 0 : inventory.getLockedNum());
        inventoryMapper.insert(inventory);
    }

    @Override
    @Transactional
    public void updateInventory(Inventory inventory) {
        validateInventory(inventory, true);
        Inventory oldInventory = inventoryMapper.findById(inventory.getId());
        if (oldInventory == null) {
            throw new BusinessException("库存不存在");
        }
        int lockedNum = oldInventory.getLockedNum() == null ? 0 : oldInventory.getLockedNum();
        if (inventory.getStockNum() < lockedNum) {
            throw new BusinessException("库存数量不能小于已锁定库存");
        }
        inventory.setLockedNum(lockedNum);
        inventoryMapper.updateManual(inventory);
    }

    @Override
    @Transactional
    public void deleteInventory(Long id) {
        Inventory inventory = inventoryMapper.findById(id);
        if (inventory == null) {
            throw new BusinessException("库存不存在");
        }
        int stockNum = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
        int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
        if (stockNum != 0 || lockedNum != 0) {
            throw new BusinessException("库存数量或锁定库存不为0，不能删除");
        }
        inventoryMapper.deleteById(id);
    }

    @Override
    public int getTotalStock() {
        Integer totalStock = inventoryMapper.getTotalStock();
        return totalStock != null ? totalStock : 0;
    }

    private InventoryVO convertToVO(Inventory inventory) {
        InventoryVO vo = new InventoryVO();
        vo.setId(inventory.getId());
        vo.setProductId(inventory.getProductId());
        vo.setWarehouseId(inventory.getWarehouseId());
        vo.setLocationId(inventory.getLocationId());
        vo.setStockNum(inventory.getStockNum());
        vo.setLockedNum(inventory.getLockedNum());
        int stockNum = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
        int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
        vo.setAvailableNum(stockNum - lockedNum);
        if (inventory.getUpdateTime() != null) {
            vo.setUpdateTime(inventory.getUpdateTime().format(MINUTE_FORMATTER));
        }

        Product product = productMapper.findById(inventory.getProductId());
        if (product != null) {
            vo.setProductName(product.getProductName());
            vo.setSkuCode(product.getSkuCode());
        }

        Warehouse warehouse = warehouseMapper.findById(inventory.getWarehouseId());
        if (warehouse != null) {
            vo.setWarehouseName(warehouse.getWarehouseName());
        }

        if (inventory.getLocationId() != null) {
            Location location = locationMapper.findById(inventory.getLocationId());
            if (location != null) {
                vo.setLocationCode(location.getLocationCode());
            }
        }
        return vo;
    }

    private List<InventoryVO> convertToVOs(List<Inventory> inventories) {
        List<InventoryVO> result = new ArrayList<>();
        for (Inventory inventory : inventories) {
            result.add(convertToVO(inventory));
        }
        return result;
    }

    private void validateInventory(Inventory inventory, boolean requireId) {
        if (inventory == null) {
            throw new BusinessException("库存信息不能为空");
        }
        if (requireId && inventory.getId() == null) {
            throw new BusinessException("库存ID不能为空");
        }
        if (inventory.getProductId() == null || productMapper.findById(inventory.getProductId()) == null) {
            throw new BusinessException("商品不存在");
        }
        if (inventory.getWarehouseId() == null || warehouseMapper.findById(inventory.getWarehouseId()) == null) {
            throw new BusinessException("仓库不存在");
        }
        if (inventory.getLocationId() != null) {
            Location location = locationMapper.findById(inventory.getLocationId());
            if (location == null || !inventory.getWarehouseId().equals(location.getWarehouseId())) {
                throw new BusinessException("库位不属于当前仓库");
            }
            ensureLocationAvailableForProduct(inventory.getWarehouseId(), inventory.getLocationId(), inventory.getProductId());
        }
        if (inventory.getStockNum() == null || inventory.getStockNum() < 0) {
            throw new BusinessException("库存数量不能小于0");
        }
        int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
        if (lockedNum < 0 || inventory.getStockNum() < lockedNum) {
            throw new BusinessException("库存数量不能小于已锁定库存");
        }
    }

    private String normalizeSearch(String search) {
        return search == null || search.trim().isEmpty() ? null : search.trim();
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
}

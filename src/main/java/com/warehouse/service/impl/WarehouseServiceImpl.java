package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Location;
import com.warehouse.entity.Warehouse;
import com.warehouse.mapper.LocationMapper;
import com.warehouse.mapper.WarehouseMapper;
import com.warehouse.service.WarehouseService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class WarehouseServiceImpl implements WarehouseService {

    private static final String WAREHOUSE_CODE_PREFIX = "WH";
    private static final int WAREHOUSE_CODE_WIDTH = 6;
    private static final AtomicLong TEMP_CODE_SEQUENCE = new AtomicLong();

    private final WarehouseMapper warehouseMapper;

    private final LocationMapper locationMapper;

    public WarehouseServiceImpl(WarehouseMapper warehouseMapper, LocationMapper locationMapper) {
        this.warehouseMapper = warehouseMapper;
        this.locationMapper = locationMapper;
    }

    @Override
    public List<Warehouse> list(String search,
                                Integer status,
                                String inventoryStatus,
                                Integer minStock,
                                Integer maxStock,
                                Integer minLocationCount,
                                Integer maxLocationCount,
                                String flowStartDate,
                                String flowEndDate) {
        if (isBlank(search)
                && status == null
                && isBlank(inventoryStatus)
                && minStock == null
                && maxStock == null
                && minLocationCount == null
                && maxLocationCount == null
                && isBlank(flowStartDate)
                && isBlank(flowEndDate)) {
            return warehouseMapper.findAll();
        }
        return warehouseMapper.selectByCondition(normalizeSearch(search), status, inventoryStatus, minStock, maxStock, minLocationCount, maxLocationCount, flowStartDate, flowEndDate);
    }

    @Override
    public List<Warehouse> getWarehouseList() {
        return warehouseMapper.findAll();
    }

    @Override
    public Warehouse getWarehouseById(Long id) {
        Warehouse warehouse = warehouseMapper.findById(id);
        if (warehouse == null) {
            throw new BusinessException("仓库不存在");
        }
        return warehouse;
    }

    @Override
    @Transactional
    public void addWarehouse(Warehouse warehouse) {
        validateWarehouse(warehouse, false);
        warehouse.setWarehouseName(warehouse.getWarehouseName().trim());
        warehouse.setWarehouseType(trimToNull(warehouse.getWarehouseType()));
        warehouse.setAddress(trimToNull(warehouse.getAddress()));
        warehouse.setContactPerson(trimToNull(warehouse.getContactPerson()));
        warehouse.setContactPhone(trimToNull(warehouse.getContactPhone()));
        warehouse.setSortNo(warehouse.getSortNo() == null ? 0 : warehouse.getSortNo());
        warehouse.setRemark(trimToNull(warehouse.getRemark()));
        warehouse.setStatus(warehouse.getStatus() == null ? 1 : warehouse.getStatus());
        insertWithTemporaryCode(warehouse);
        assignBusinessCode(warehouse);
    }

    @Override
    @Transactional
    public void updateWarehouse(Warehouse warehouse) {
        validateWarehouse(warehouse, true);
        Warehouse oldWarehouse = warehouseMapper.findById(warehouse.getId());
        if (oldWarehouse == null) {
            throw new BusinessException("仓库不存在");
        }
        Warehouse existWarehouse = warehouseMapper.findByCode(warehouse.getWarehouseCode().trim());
        if (existWarehouse != null && !existWarehouse.getId().equals(warehouse.getId())) {
            throw new BusinessException("仓库编码已存在");
        }
        warehouse.setWarehouseCode(warehouse.getWarehouseCode().trim());
        warehouse.setWarehouseName(warehouse.getWarehouseName().trim());
        warehouse.setWarehouseType(trimToNull(warehouse.getWarehouseType()));
        warehouse.setAddress(trimToNull(warehouse.getAddress()));
        warehouse.setContactPerson(trimToNull(warehouse.getContactPerson()));
        warehouse.setContactPhone(trimToNull(warehouse.getContactPhone()));
        warehouse.setSortNo(warehouse.getSortNo() == null ? 0 : warehouse.getSortNo());
        warehouse.setRemark(trimToNull(warehouse.getRemark()));
        warehouse.setStatus(warehouse.getStatus() == null ? oldWarehouse.getStatus() : warehouse.getStatus());
        warehouseMapper.update(warehouse);
    }

    @Override
    @Transactional
    public void deleteWarehouse(Long id) {
        Warehouse warehouse = warehouseMapper.findById(id);
        if (warehouse == null) {
            throw new BusinessException("仓库不存在");
        }
        if (warehouseMapper.countInventoryByWarehouseId(id) > 0) {
            throw new BusinessException("仓库存在库存，不能删除");
        }
        if (warehouseMapper.countLocationByWarehouseId(id) > 0) {
            throw new BusinessException("仓库存在库位，不能删除");
        }
        warehouseMapper.delete(id);
    }

    @Override
    public List<Location> getLocationList(Long warehouseId,
                                          String search,
                                          Integer status,
                                          String occupancyStatus,
                                          String productSearch,
                                          Integer minStock,
                                          Integer maxStock,
                                          String flowStartDate,
                                          String flowEndDate) {
        return locationMapper.findAll(warehouseId, normalizeSearch(search), status, occupancyStatus, normalizeSearch(productSearch), minStock, maxStock, flowStartDate, flowEndDate);
    }

    @Override
    public Location getLocationById(Long id) {
        Location location = locationMapper.findById(id);
        if (location == null) {
            throw new BusinessException("库位不存在");
        }
        return location;
    }

    @Override
    @Transactional
    public void addLocation(Location location) {
        validateLocation(location, false);
        Location existLocation = locationMapper.findByCode(location.getLocationCode().trim());
        if (existLocation != null) {
            throw new BusinessException("库位编码已存在");
        }
        location.setLocationCode(location.getLocationCode().trim());
        location.setLocationName(trimToNull(location.getLocationName()));
        location.setLocationType(trimToNull(location.getLocationType()));
        location.setAreaCode(trimToNull(location.getAreaCode()));
        location.setAisleCode(trimToNull(location.getAisleCode()));
        location.setShelfCode(trimToNull(location.getShelfCode()));
        location.setBinCode(trimToNull(location.getBinCode()));
        location.setAllowMixedProduct(location.getAllowMixedProduct() == null ? 0 : location.getAllowMixedProduct());
        location.setSortNo(location.getSortNo() == null ? 0 : location.getSortNo());
        location.setRemark(trimToNull(location.getRemark()));
        location.setStatus(location.getStatus() == null ? 1 : location.getStatus());
        locationMapper.insert(location);
    }

    @Override
    @Transactional
    public void updateLocation(Location location) {
        validateLocation(location, true);
        Location oldLocation = locationMapper.findById(location.getId());
        if (oldLocation == null) {
            throw new BusinessException("库位不存在");
        }
        Location existLocation = locationMapper.findByCode(location.getLocationCode().trim());
        if (existLocation != null && !existLocation.getId().equals(location.getId())) {
            throw new BusinessException("库位编码已存在");
        }
        location.setLocationCode(location.getLocationCode().trim());
        location.setLocationName(trimToNull(location.getLocationName()));
        location.setLocationType(trimToNull(location.getLocationType()));
        location.setAreaCode(trimToNull(location.getAreaCode()));
        location.setAisleCode(trimToNull(location.getAisleCode()));
        location.setShelfCode(trimToNull(location.getShelfCode()));
        location.setBinCode(trimToNull(location.getBinCode()));
        location.setAllowMixedProduct(location.getAllowMixedProduct() == null ? 0 : location.getAllowMixedProduct());
        location.setSortNo(location.getSortNo() == null ? 0 : location.getSortNo());
        location.setRemark(trimToNull(location.getRemark()));
        location.setStatus(location.getStatus() == null ? oldLocation.getStatus() : location.getStatus());
        locationMapper.update(location);
    }

    @Override
    @Transactional
    public void deleteLocation(Long id) {
        Location location = locationMapper.findById(id);
        if (location == null) {
            throw new BusinessException("库位不存在");
        }
        int inventoryCount = locationMapper.countInventoryByLocationId(id);
        if (inventoryCount > 0) {
            throw new BusinessException("库位存在库存，不能删除");
        }
        locationMapper.delete(id);
    }

    private void validateLocation(Location location, boolean requireId) {
        if (location == null) {
            throw new BusinessException("库位信息不能为空");
        }
        if (requireId && location.getId() == null) {
            throw new BusinessException("库位ID不能为空");
        }
        if (location.getWarehouseId() == null || warehouseMapper.findById(location.getWarehouseId()) == null) {
            throw new BusinessException("所属仓库不存在");
        }
        if (isBlank(location.getLocationCode())) {
            throw new BusinessException("库位编码不能为空");
        }
        if (location.getStatus() != null && location.getStatus() != 0 && location.getStatus() != 1) {
            throw new BusinessException("库位状态参数错误");
        }
        if (location.getAllowMixedProduct() != null
                && location.getAllowMixedProduct() != 0
                && location.getAllowMixedProduct() != 1) {
            throw new BusinessException("库位混放标记只能是是或否");
        }
    }

    private void validateWarehouse(Warehouse warehouse, boolean requireId) {
        if (warehouse == null) {
            throw new BusinessException("仓库信息不能为空");
        }
        if (requireId && warehouse.getId() == null) {
            throw new BusinessException("仓库ID不能为空");
        }
        if (requireId && isBlank(warehouse.getWarehouseCode())) {
            throw new BusinessException("仓库编码不能为空");
        }
        if (isBlank(warehouse.getWarehouseName())) {
            throw new BusinessException("仓库名称不能为空");
        }
        if (warehouse.getStatus() != null && warehouse.getStatus() != 0 && warehouse.getStatus() != 1) {
            throw new BusinessException("仓库状态参数错误");
        }
        if (warehouse.getAreaSize() != null && warehouse.getAreaSize().signum() < 0) {
            throw new BusinessException("仓库面积不能小于0");
        }
        if (warehouse.getCapacity() != null && warehouse.getCapacity() < 0) {
            throw new BusinessException("仓库容量不能小于0");
        }
    }

    private String normalizeSearch(String search) {
        return isBlank(search) ? null : search.trim();
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void insertWithTemporaryCode(Warehouse warehouse) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            warehouse.setWarehouseCode(generateTemporaryCode());
            try {
                warehouseMapper.insert(warehouse);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 3) {
                    throw new BusinessException("仓库临时编码生成失败，请重试");
                }
            }
        }
    }

    private void assignBusinessCode(Warehouse warehouse) {
        if (warehouse.getId() == null) {
            throw new BusinessException("仓库编码生成失败，请重试");
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            String warehouseCode = formatWarehouseCode(warehouse.getId(), attempt);
            try {
                warehouseMapper.updateWarehouseCode(warehouse.getId(), warehouseCode);
                warehouse.setWarehouseCode(warehouseCode);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 9) {
                    throw new BusinessException("仓库编码生成失败，请重试");
                }
            }
        }
    }

    private String generateTemporaryCode() {
        long sequence = TEMP_CODE_SEQUENCE.updateAndGet((value) -> value >= 999999 ? 1 : value + 1);
        return "TMP" + System.currentTimeMillis() + String.format("%06d", sequence);
    }

    private String formatWarehouseCode(Long warehouseId, int attempt) {
        String baseCode = WAREHOUSE_CODE_PREFIX + String.format("%0" + WAREHOUSE_CODE_WIDTH + "d", warehouseId);
        return attempt == 0 ? baseCode : baseCode + "-" + attempt;
    }
}

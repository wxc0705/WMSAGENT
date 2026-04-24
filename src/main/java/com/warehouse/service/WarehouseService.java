package com.warehouse.service;

import com.warehouse.entity.Location;
import com.warehouse.entity.Warehouse;

import java.util.List;

public interface WarehouseService {
    List<Warehouse> list(String search,
                         Integer status,
                         String inventoryStatus,
                         Integer minStock,
                         Integer maxStock,
                         Integer minLocationCount,
                         Integer maxLocationCount,
                         String flowStartDate,
                         String flowEndDate);

    List<Warehouse> getWarehouseList();

    Warehouse getWarehouseById(Long id);

    void addWarehouse(Warehouse warehouse);

    void updateWarehouse(Warehouse warehouse);

    void deleteWarehouse(Long id);

    List<Location> getLocationList(Long warehouseId,
                                   String search,
                                   Integer status,
                                   String occupancyStatus,
                                   String productSearch,
                                   Integer minStock,
                                   Integer maxStock,
                                   String flowStartDate,
                                   String flowEndDate);

    Location getLocationById(Long id);

    void addLocation(Location location);

    void updateLocation(Location location);

    void deleteLocation(Long id);
}

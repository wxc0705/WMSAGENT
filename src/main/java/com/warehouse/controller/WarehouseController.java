package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.Location;
import com.warehouse.entity.Warehouse;
import com.warehouse.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping("/warehouse/list")
    public Result<List<Warehouse>> listWarehouses(@RequestParam(required = false) String search,
                                                  @RequestParam(required = false) Integer status,
                                                  @RequestParam(required = false) String inventoryStatus,
                                                  @RequestParam(required = false) Integer minStock,
                                                  @RequestParam(required = false) Integer maxStock,
                                                  @RequestParam(required = false) Integer minLocationCount,
                                                  @RequestParam(required = false) Integer maxLocationCount,
                                                  @RequestParam(required = false) String flowStartDate,
                                                  @RequestParam(required = false) String flowEndDate) {
        return Result.success(warehouseService.list(search, status, inventoryStatus, minStock, maxStock, minLocationCount, maxLocationCount, flowStartDate, flowEndDate));
    }

    @GetMapping("/warehouse/get/{id}")
    public Result<Warehouse> getWarehouse(@PathVariable Long id) {
        return Result.success(warehouseService.getWarehouseById(id));
    }

    @PostMapping("/warehouse/add")
    public Result<Void> addWarehouse(@Valid @RequestBody Warehouse warehouse) {
        warehouseService.addWarehouse(warehouse);
        return Result.success();
    }

    @PostMapping("/warehouse/update")
    public Result<Void> updateWarehouse(@Valid @RequestBody Warehouse warehouse) {
        warehouseService.updateWarehouse(warehouse);
        return Result.success();
    }

    @DeleteMapping("/warehouse/delete/{id}")
    public Result<Void> deleteWarehouse(@PathVariable Long id) {
        warehouseService.deleteWarehouse(id);
        return Result.success();
    }

    @GetMapping("/location/list")
    public Result<List<Location>> listLocations(@RequestParam(required = false) Long warehouseId,
                                                @RequestParam(required = false) String search,
                                                @RequestParam(required = false) Integer status,
                                                @RequestParam(required = false) String occupancyStatus,
                                                @RequestParam(required = false) String productSearch,
                                                @RequestParam(required = false) Integer minStock,
                                                @RequestParam(required = false) Integer maxStock,
                                                @RequestParam(required = false) String flowStartDate,
                                                @RequestParam(required = false) String flowEndDate) {
        return Result.success(warehouseService.getLocationList(warehouseId, search, status, occupancyStatus, productSearch, minStock, maxStock, flowStartDate, flowEndDate));
    }

    @GetMapping("/location/get/{id}")
    public Result<Location> getLocation(@PathVariable Long id) {
        return Result.success(warehouseService.getLocationById(id));
    }

    @PostMapping("/location/add")
    public Result<Void> addLocation(@Valid @RequestBody Location location) {
        warehouseService.addLocation(location);
        return Result.success();
    }

    @PostMapping("/location/update")
    public Result<Void> updateLocation(@Valid @RequestBody Location location) {
        warehouseService.updateLocation(location);
        return Result.success();
    }

    @DeleteMapping("/location/delete/{id}")
    public Result<Void> deleteLocation(@PathVariable Long id) {
        warehouseService.deleteLocation(id);
        return Result.success();
    }
}

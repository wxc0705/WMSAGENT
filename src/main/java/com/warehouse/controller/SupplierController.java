package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.Supplier;
import com.warehouse.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/supplier")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping("/list")
    public Result<List<Supplier>> list(@RequestParam(required = false) String search,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String supplierType,
                       @RequestParam(required = false) String supplierLevel,
                       @RequestParam(required = false) String settlementMethod,
                       @RequestParam(required = false) String supplyStartDate,
                       @RequestParam(required = false) String supplyEndDate) {
        List<Supplier> suppliers = supplierService.list(search, status, supplierType, supplierLevel, settlementMethod, supplyStartDate, supplyEndDate);
        return Result.success(suppliers);
    }

    @GetMapping("/get/{id}")
    public Result<Supplier> get(@PathVariable Long id) {
        Supplier supplier = supplierService.getById(id);
        return Result.success(supplier);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody Supplier supplier) {
        supplierService.add(supplier);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody Supplier supplier) {
        supplierService.update(supplier);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        supplierService.delete(id);
        return Result.success();
    }
}

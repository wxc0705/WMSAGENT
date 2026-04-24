package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.Supplier;
import com.warehouse.service.SupplierService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/supplier")
public class SupplierController {

    @Resource
    private SupplierService supplierService;

    @GetMapping("/list")
    public Result list(@RequestParam(required = false) String search,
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
    public Result get(@PathVariable Long id) {
        Supplier supplier = supplierService.getById(id);
        return Result.success(supplier);
    }

    @PostMapping("/add")
    public Result add(@RequestBody Supplier supplier) {
        supplierService.add(supplier);
        return Result.success();
    }

    @PostMapping("/update")
    public Result update(@RequestBody Supplier supplier) {
        supplierService.update(supplier);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        supplierService.delete(id);
        return Result.success();
    }
}

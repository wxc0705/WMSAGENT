package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.dto.ProductDTO;
import com.warehouse.entity.Product;
import com.warehouse.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/product")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/list")
    public Result<List<Product>> list(@RequestParam(required = false) String search,
                                      @RequestParam(required = false) Integer status,
                                      @RequestParam(required = false) String stockStatus,
                                      @RequestParam(required = false) String unit,
                                      @RequestParam(required = false) Integer minStock,
                                      @RequestParam(required = false) Integer maxStock,
                                      @RequestParam(required = false) String flowStartDate,
                                      @RequestParam(required = false) String flowEndDate) {
        List<Product> products = productService.list(search, status, stockStatus, unit, minStock, maxStock, flowStartDate, flowEndDate);
        return Result.success(products);
    }

    @GetMapping("/get/{id}")
    public Result<Product> get(@PathVariable Long id) {
        return Result.success(productService.getProductById(id));
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody ProductDTO productDTO) {
        productService.addProduct(productDTO);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody ProductDTO productDTO) {
        productService.updateProduct(productDTO);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        productService.deleteProduct(id);
        return Result.success();
    }
}

package com.warehouse.service;

import com.warehouse.dto.ProductDTO;
import com.warehouse.entity.Product;

import java.util.List;

public interface ProductService {
    List<Product> list(String search,
                       Integer status,
                       String stockStatus,
                       String unit,
                       Integer minStock,
                       Integer maxStock,
                       String flowStartDate,
                       String flowEndDate);

    List<Product> getProductList();

    Product getProductById(Long id);

    void addProduct(ProductDTO productDTO);

    void updateProduct(ProductDTO productDTO);

    void deleteProduct(Long id);

    int getProductCount();
}

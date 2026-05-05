package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.dto.ProductDTO;
import com.warehouse.entity.Product;
import com.warehouse.mapper.ProductMapper;
import com.warehouse.service.ProductService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ProductServiceImpl implements ProductService {

    private final ProductMapper productMapper;

    public ProductServiceImpl(ProductMapper productMapper) {
        this.productMapper = productMapper;
    }

    @Override
    public List<Product> list(String search,
                              Integer status,
                              String stockStatus,
                              String unit,
                              Integer minStock,
                              Integer maxStock,
                              String flowStartDate,
                              String flowEndDate) {
        if (isBlank(search)
                && status == null
                && isBlank(stockStatus)
                && isBlank(unit)
                && minStock == null
                && maxStock == null
                && isBlank(flowStartDate)
                && isBlank(flowEndDate)) {
            return productMapper.findAll();
        }
        return productMapper.selectByCondition(
                trimToNull(search),
                status,
                trimToNull(stockStatus),
                trimToNull(unit),
                minStock,
                maxStock,
                trimToNull(flowStartDate),
                trimToNull(flowEndDate)
        );
    }

    @Override
    public List<Product> getProductList() {
        return productMapper.findAll();
    }

    @Override
    public Product getProductById(Long id) {
        Product product = productMapper.findById(id);
        if (product == null) {
            throw new BusinessException("商品不存在");
        }
        return product;
    }

    @Override
    @Transactional
    public void addProduct(ProductDTO productDTO) {
        validateProduct(productDTO, false);
        Product product = buildProduct(productDTO);
        productMapper.insert(product);
    }

    @Override
    @Transactional
    public void updateProduct(ProductDTO productDTO) {
        validateProduct(productDTO, true);
        Product product = productMapper.findById(productDTO.getId());
        if (product == null) {
            throw new BusinessException("商品不存在");
        }
        Product update = buildProduct(productDTO);
        update.setId(productDTO.getId());
        productMapper.update(update);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        Product product = productMapper.findById(id);
        if (product == null) {
            throw new BusinessException("商品不存在");
        }
        if (productMapper.countReferences(id) > 0) {
            throw new BusinessException("商品已被库存或业务单据引用，不能删除");
        }
        productMapper.deleteById(id);
    }

    @Override
    public int getProductCount() {
        return productMapper.countAll();
    }

    private Product buildProduct(ProductDTO productDTO) {
        Product product = new Product();
        product.setSkuCode(productDTO.getSkuCode().trim());
        product.setBarcode(trimToNull(productDTO.getBarcode()));
        product.setProductName(productDTO.getProductName().trim());
        product.setCategoryName(trimToNull(productDTO.getCategoryName()));
        product.setBrandName(trimToNull(productDTO.getBrandName()));
        product.setSpec(trimToNull(productDTO.getSpec()));
        product.setUnit(productDTO.getUnit().trim());
        product.setSalePrice(defaultMoney(productDTO.getSalePrice()));
        product.setPurchasePrice(defaultMoney(productDTO.getPurchasePrice()));
        product.setSafeStock(defaultInteger(productDTO.getSafeStock()));
        product.setStatus(productDTO.getStatus() == null ? 1 : productDTO.getStatus());
        product.setRemark(trimToNull(productDTO.getRemark()));
        return product;
    }

    private void validateProduct(ProductDTO productDTO, boolean requireId) {
        if (productDTO == null) {
            throw new BusinessException("商品信息不能为空");
        }
        if (requireId && productDTO.getId() == null) {
            throw new BusinessException("商品ID不能为空");
        }
        if (isBlank(productDTO.getSkuCode())) {
            throw new BusinessException("SKU编码不能为空");
        }
        if (isBlank(productDTO.getProductName())) {
            throw new BusinessException("商品名称不能为空");
        }
        if (isBlank(productDTO.getUnit())) {
            throw new BusinessException("单位不能为空");
        }
        if (productDTO.getSalePrice() != null && productDTO.getSalePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("建议售价不能小于0");
        }
        if (productDTO.getPurchasePrice() != null && productDTO.getPurchasePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("参考采购价不能小于0");
        }
        if (productDTO.getSafeStock() != null && productDTO.getSafeStock() < 0) {
            throw new BusinessException("安全库存不能小于0");
        }
        if (productDTO.getStatus() != null && productDTO.getStatus() != 0 && productDTO.getStatus() != 1) {
            throw new BusinessException("商品状态只能是正常或停用");
        }
    }

    private BigDecimal defaultMoney(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Integer defaultInteger(Integer value) {
        return value == null ? 0 : value;
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

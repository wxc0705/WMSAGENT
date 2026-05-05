package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Customer;
import com.warehouse.mapper.CustomerMapper;
import com.warehouse.service.CustomerService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class CustomerServiceImpl implements CustomerService {

    private static final String CUSTOMER_CODE_PREFIX = "KH";
    private static final int CUSTOMER_CODE_WIDTH = 6;
    private static final AtomicLong TEMP_CODE_SEQUENCE = new AtomicLong();

    private final CustomerMapper customerMapper;

    public CustomerServiceImpl(CustomerMapper customerMapper) {
        this.customerMapper = customerMapper;
    }

    @Override
    public List<Customer> list(String search,
                               Integer status,
                               String customerLevel,
                               String activityStatus,
                               String orderStartDate,
                               String orderEndDate,
                               BigDecimal minAmount,
                               BigDecimal maxAmount) {
        String keyword = search == null || search.trim().isEmpty() ? null : search.trim();
        if (keyword == null
                && status == null
                && isBlank(customerLevel)
                && isBlank(activityStatus)
                && isBlank(orderStartDate)
                && isBlank(orderEndDate)
                && minAmount == null
                && maxAmount == null) {
            return customerMapper.selectAll();
        }
        return customerMapper.selectByCondition(keyword, status, customerLevel, activityStatus, orderStartDate, orderEndDate, minAmount, maxAmount);
    }

    @Override
    public Customer getById(Long id) {
        return customerMapper.selectById(id);
    }

    @Override
    @Transactional
    public void add(Customer customer) {
        if (isBlank(customer.getCustomerName())) {
            throw new BusinessException("客户名称不能为空");
        }
        if (customer.getStatus() == null) {
            customer.setStatus(1);
        }
        insertWithTemporaryCode(customer);
        assignBusinessCode(customer);
    }

    @Override
    @Transactional
    public void update(Customer customer) {
        if (isBlank(customer.getCustomerName())) {
            throw new BusinessException("客户名称不能为空");
        }
        customerMapper.update(customer);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        customerMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void insertWithTemporaryCode(Customer customer) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            customer.setCustomerCode(generateTemporaryCode());
            try {
                customerMapper.insert(customer);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 3) {
                    throw new BusinessException("客户临时编码生成失败，请重试");
                }
            }
        }
    }

    private void assignBusinessCode(Customer customer) {
        if (customer.getId() == null) {
            throw new BusinessException("客户编码生成失败，请重试");
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            String customerCode = formatCustomerCode(customer.getId(), attempt);
            try {
                customerMapper.updateCustomerCode(customer.getId(), customerCode);
                customer.setCustomerCode(customerCode);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 9) {
                    throw new BusinessException("客户编码生成失败，请重试");
                }
            }
        }
    }

    private String generateTemporaryCode() {
        long sequence = TEMP_CODE_SEQUENCE.updateAndGet((value) -> value >= 999999 ? 1 : value + 1);
        return "TMP" + System.currentTimeMillis() + String.format("%06d", sequence);
    }

    private String formatCustomerCode(Long customerId, int attempt) {
        String baseCode = CUSTOMER_CODE_PREFIX + String.format("%0" + CUSTOMER_CODE_WIDTH + "d", customerId);
        return attempt == 0 ? baseCode : baseCode + "-" + attempt;
    }
}

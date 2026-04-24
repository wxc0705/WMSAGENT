package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.Customer;
import com.warehouse.service.CustomerService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/customer")
public class CustomerController {

    @Resource
    private CustomerService customerService;

    @GetMapping("/list")
    public Result list(@RequestParam(required = false) String search,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String customerLevel,
                       @RequestParam(required = false) String activityStatus,
                       @RequestParam(required = false) String orderStartDate,
                       @RequestParam(required = false) String orderEndDate,
                       @RequestParam(required = false) BigDecimal minAmount,
                       @RequestParam(required = false) BigDecimal maxAmount) {
        List<Customer> customers = customerService.list(search, status, customerLevel, activityStatus, orderStartDate, orderEndDate, minAmount, maxAmount);
        return Result.success(customers);
    }

    @GetMapping("/get/{id}")
    public Result get(@PathVariable Long id) {
        Customer customer = customerService.getById(id);
        return Result.success(customer);
    }

    @PostMapping("/add")
    public Result add(@RequestBody Customer customer) {
        customerService.add(customer);
        return Result.success();
    }

    @PostMapping("/update")
    public Result update(@RequestBody Customer customer) {
        customerService.update(customer);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        customerService.delete(id);
        return Result.success();
    }
}

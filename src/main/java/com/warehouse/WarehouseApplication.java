package com.warehouse;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// 如果不需要 Redis，取消下面的注释
@SpringBootApplication(exclude = {
        org.redisson.spring.starter.RedissonAutoConfigurationV2.class
})
// @SpringBootApplication
@MapperScan("com.warehouse.mapper")
public class WarehouseApplication {
    public static void main(String[] args) {
        SpringApplication.run(WarehouseApplication.class, args);
    }
}

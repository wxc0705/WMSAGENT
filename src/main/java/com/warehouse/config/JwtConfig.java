package com.warehouse.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "jwt")  // 指定配置文件的前缀
public class JwtConfig {
    private String secret;
    private Long expiration;
}

package com.warehouse.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class User {
    private Long id;
    private String username;
    @JsonIgnore
    private String password;
    private String realName;
    private String role;
    private Integer status;
    private Integer authVersion;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

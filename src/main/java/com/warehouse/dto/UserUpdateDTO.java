package com.warehouse.dto;

import lombok.Data;

@Data
public class UserUpdateDTO {
    private Long id;
    private String realName;
    private String role;
    private Integer status;
}

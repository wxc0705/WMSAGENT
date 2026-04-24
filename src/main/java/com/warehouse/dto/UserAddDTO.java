package com.warehouse.dto;

import lombok.Data;

@Data
public class UserAddDTO {
    private String username;
    private String password;
    private String realName;
    private String role;
}

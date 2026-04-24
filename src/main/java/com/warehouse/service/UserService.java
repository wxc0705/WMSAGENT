package com.warehouse.service;

import com.warehouse.dto.LoginDTO;
import com.warehouse.dto.UserAddDTO;
import com.warehouse.dto.UserUpdateDTO;
import com.warehouse.entity.User;
import com.warehouse.vo.LoginVO;

import java.util.List;

public interface UserService {
    LoginVO login(LoginDTO loginDTO);

    List<User> getUserList();

    void addUser(UserAddDTO userAddDTO);

    void updateUser(UserUpdateDTO userUpdateDTO);

    void updateStatus(Long id, Integer status);

    User getUserByUsername(String username);
}

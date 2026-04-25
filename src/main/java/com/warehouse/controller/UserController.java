package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.dto.LoginDTO;
import com.warehouse.dto.UserAddDTO;
import com.warehouse.dto.UserUpdateDTO;
import com.warehouse.entity.User;
import com.warehouse.service.UserService;
import com.warehouse.vo.LoginVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user")
public class UserController {

    @Autowired
    private UserService userService;

    // 用户登录进行鉴权 传参类型 LoginDTO类
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO loginDTO) {
        LoginVO loginVO = userService.login(loginDTO);
        return Result.success(loginVO);
    }

    @GetMapping("/list")
    public Result<List<User>> list(HttpServletRequest request) {
        String role = (String) request.getAttribute("role"); // 使用 getAttribute 获取用户 role 角色
        if (!isAdmin(role)) {
            return Result.error("无权限");
        }
        return Result.success(userService.getUserList());
    }

    // 只有管理员权限才能添加用户
    @PostMapping("/add")
    public Result<Void> add(@RequestBody UserAddDTO userAddDTO, HttpServletRequest request) {
        String role = (String) request.getAttribute("role");
        if (!isAdmin(role)) { // 判断用户角色是否为管理员
            return Result.error("无权限");
        }
        userService.addUser(userAddDTO);
        return Result.success();
    }

    // 只用管理员更新用户
    @PutMapping("/update")
    public Result<Void> update(@RequestBody UserUpdateDTO userUpdateDTO, HttpServletRequest request) {
        String role = (String) request.getAttribute("role");
        if (!isAdmin(role)) {
            return Result.error("无权限");
        }
        userService.updateUser(userUpdateDTO);
        return Result.success();
    }

    // 只有管理员权限才能更新用户状态
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status, HttpServletRequest request) {
        String role = (String) request.getAttribute("role");
        if (!isAdmin(role)) {
            return Result.error("无权限");
        }
        userService.updateStatus(id, status);
        return Result.success();
    }

    // 用户的注册与添加用户公用
    @PostMapping("/register")
    public Result<Void> register(@RequestBody UserAddDTO userAddDTO) {
        userService.addUser(userAddDTO);
        return Result.success();
    }

    // 获取用户信息
    @GetMapping("/info")
    public Result<User> info(HttpServletRequest request) {
        String username = (String) request.getAttribute("username");
        User user = userService.getUserByUsername(username);
        return Result.success(user);
    }

    // 用户退出登录
    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.success();
    }


    // 判断用户角色是否为管理员
    private boolean isAdmin(String role) {
        return "ADMIN".equals(role) || "Administrator".equals(role);
    }
}

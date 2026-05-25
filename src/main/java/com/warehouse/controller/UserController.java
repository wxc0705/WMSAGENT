package com.warehouse.controller;

import com.warehouse.common.RequestUserContext;
import com.warehouse.common.BusinessException;
import com.warehouse.common.Result;
import com.warehouse.dto.LoginDTO;
import com.warehouse.dto.UserAddDTO;
import com.warehouse.dto.UserUpdateDTO;
import com.warehouse.entity.User;
import com.warehouse.service.PermissionService;
import com.warehouse.service.UserService;
import com.warehouse.vo.LoginVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserService userService;
    private final PermissionService permissionService;

    public UserController(UserService userService, PermissionService permissionService) {
        this.userService = userService;
        this.permissionService = permissionService;
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO loginDTO) {
        return Result.success(userService.login(loginDTO));
    }

    @GetMapping("/list")
    public Result<List<User>> list(HttpServletRequest request) {
        if (!permissionService.hasActionPermission(RequestUserContext.currentUserId(request), "system", "view")) {
            throw BusinessException.forbidden("无权限");
        }
        return Result.success(userService.getUserList());
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody UserAddDTO userAddDTO, HttpServletRequest request) {
        if (!permissionService.hasActionPermission(RequestUserContext.currentUserId(request), "system", "add")) {
            throw BusinessException.forbidden("无权限");
        }
        userService.addUser(userAddDTO);
        return Result.success();
    }

    @PutMapping("/update")
    public Result<Void> update(@Valid @RequestBody UserUpdateDTO userUpdateDTO, HttpServletRequest request) {
        if (!permissionService.hasActionPermission(RequestUserContext.currentUserId(request), "system", "edit")) {
            throw BusinessException.forbidden("无权限");
        }
        userService.updateUser(userUpdateDTO);
        return Result.success();
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id,
                                     @RequestParam Integer status,
        HttpServletRequest request) {
        if (!permissionService.hasActionPermission(RequestUserContext.currentUserId(request), "system", "edit")) {
            throw BusinessException.forbidden("无权限");
        }
        userService.updateStatus(id, status);
        return Result.success();
    }

    @GetMapping("/info")
    public Result<User> info(HttpServletRequest request) {
        String username = (String) request.getAttribute("username");
        User user = userService.getUserByUsername(username);
        return Result.success(user);
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.success();
    }
}

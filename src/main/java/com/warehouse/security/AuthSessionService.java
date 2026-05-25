package com.warehouse.security;

import com.warehouse.common.BusinessException;
import com.warehouse.common.JwtUtil;
import com.warehouse.entity.User;
import com.warehouse.mapper.UserMapper;
import com.warehouse.service.PermissionService;
import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthSessionService {

    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final PermissionService permissionService;

    public AuthSessionService(JwtUtil jwtUtil,
                              UserMapper userMapper,
                              PermissionService permissionService) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
        this.permissionService = permissionService;
    }

    public AuthenticatedUser authenticate(String token) {
        Claims claims = jwtUtil.parseToken(token);
        Long userId = Long.parseLong(claims.getSubject());
        User user = userMapper.findById(userId);
        if (user == null) {
            throw new BusinessException("登录用户不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException("用户已被禁用，请重新登录");
        }

        Integer currentVersion = user.getAuthVersion() == null ? 0 : user.getAuthVersion();
        Integer tokenVersion = jwtUtil.getAuthVersion(claims);
        if (!currentVersion.equals(tokenVersion)) {
            throw new BusinessException("登录状态已失效，请重新登录");
        }

        List<String> roles = permissionService.rolesForUser(userId);
        if (roles.isEmpty()) {
            throw new BusinessException("用户未分配有效角色");
        }
        String requestedRole = permissionService.normalizeRole((String) claims.get("role"));
        if (requestedRole == null || !roles.contains(requestedRole)) {
            throw new BusinessException("登录角色已失效，请重新登录");
        }
        String effectiveRole = permissionService.resolveEffectiveRole(requestedRole, roles);
        return new AuthenticatedUser(userId, user.getUsername(), effectiveRole, roles, currentVersion);
    }
}

package com.warehouse.interceptor;

import com.warehouse.common.JwtUtil;
import com.warehouse.service.PermissionService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Optional;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;
    private final PermissionService permissionService;

    public JwtInterceptor(JwtUtil jwtUtil, PermissionService permissionService) {
        this.jwtUtil = jwtUtil;
        this.permissionService = permissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        boolean isLogin = uri.endsWith("/api/user/login") || uri.endsWith("/user/login");
        boolean isRegister = uri.endsWith("/api/user/register") || uri.endsWith("/user/register");
        boolean isLogout = uri.endsWith("/api/user/logout") || uri.endsWith("/user/logout");
        if (isLogin || isRegister || isLogout) {
            return true;
        }

        String token = request.getHeader("Authorization");
        if (token == null || !token.startsWith("Bearer ")) {
            writeJson(response, 401, "未登录");
            return false;
        }

        token = token.substring(7);
        try {
            Claims claims = jwtUtil.parseToken(token);
            String role = permissionService.normalizeRole((String) claims.get("role"));
            request.setAttribute("userId", Long.parseLong(claims.getSubject()));
            request.setAttribute("username", claims.get("username"));
            request.setAttribute("role", role);

            Optional<PermissionService.PermissionNeed> need = permissionService.resolveHttpPermission(uri, request.getMethod());
            if (need.isPresent() && !permissionService.hasActionPermission(role, need.get().page(), need.get().action())) {
                writeJson(response, 403, "无权限访问该业务操作");
                return false;
            }
            return true;
        } catch (Exception e) {
            writeJson(response, 401, "token无效");
            return false;
        }
    }

    private void writeJson(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
    }
}

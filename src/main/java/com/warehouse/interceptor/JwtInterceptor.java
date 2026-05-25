package com.warehouse.interceptor;

import com.warehouse.security.AuthSessionService;
import com.warehouse.security.AuthenticatedUser;
import com.warehouse.service.PermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Optional;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final AuthSessionService authSessionService;
    private final PermissionService permissionService;

    public JwtInterceptor(AuthSessionService authSessionService, PermissionService permissionService) {
        this.authSessionService = authSessionService;
        this.permissionService = permissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        boolean isLogin = uri.endsWith("/api/user/login") || uri.endsWith("/user/login");
        boolean isLogout = uri.endsWith("/api/user/logout") || uri.endsWith("/user/logout");
        if (isLogin || isLogout) {
            return true;
        }

        String token = request.getHeader("Authorization");
        if (token == null || !token.startsWith("Bearer ")) {
            writeJson(response, 401, "未登录");
            return false;
        }

        try {
            AuthenticatedUser user = authSessionService.authenticate(token.substring(7));
            request.setAttribute("userId", user.userId());
            request.setAttribute("username", user.username());
            request.setAttribute("role", user.role());
            request.setAttribute("roles", user.roles());
            request.setAttribute("authVersion", user.authVersion());

            Optional<PermissionService.PermissionNeed> need = permissionService.resolveHttpPermission(uri, request.getMethod());
            if (need.isPresent() && !permissionService.hasActionPermission(user.userId(), need.get().page(), need.get().action())) {
                writeJson(response, 403, "无权限访问该业务操作");
                return false;
            }
            return true;
        } catch (Exception e) {
            writeJson(response, 401, "token无效或登录状态已失效");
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

package com.warehouse.notification;

import com.warehouse.security.AuthSessionService;
import com.warehouse.security.AuthenticatedUser;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Map;

@Component
public class NotificationHandshakeInterceptor implements HandshakeInterceptor {

    private final AuthSessionService authSessionService;

    public NotificationHandshakeInterceptor(AuthSessionService authSessionService) {
        this.authSessionService = authSessionService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request,
                                   ServerHttpResponse response,
                                   WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        String token = extractToken(request);
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            AuthenticatedUser user = authSessionService.authenticate(token);
            attributes.put("userId", user.userId());
            attributes.put("username", user.username());
            attributes.put("role", user.role());
            attributes.put("roles", user.roles());
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request,
                               ServerHttpResponse response,
                               WebSocketHandler wsHandler,
                               Exception exception) {
    }

    private String extractToken(ServerHttpRequest request) {
        List<String> tokenValues = UriComponentsBuilder.fromUri(request.getURI())
                .build()
                .getQueryParams()
                .get("token");
        if (tokenValues != null && !tokenValues.isEmpty()) {
            return cleanToken(tokenValues.get(0));
        }

        List<String> authorization = request.getHeaders().get("Authorization");
        if (authorization != null && !authorization.isEmpty()) {
            return cleanToken(authorization.get(0));
        }
        return null;
    }

    private String cleanToken(String value) {
        if (value == null) {
            return null;
        }
        String token = value.trim();
        return token.startsWith("Bearer ") ? token.substring(7) : token;
    }
}

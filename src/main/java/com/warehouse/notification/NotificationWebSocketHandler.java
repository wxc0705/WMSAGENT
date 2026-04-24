package com.warehouse.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.common.RoleNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationWebSocketHandler.class);

    private final ObjectMapper objectMapper;
    private final Map<String, ClientSession> sessions = new ConcurrentHashMap<>();

    public NotificationWebSocketHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = (Long) session.getAttributes().get("userId");
        String role = RoleNormalizer.normalize((String) session.getAttributes().get("role"));
        // WebSocket 只保存当前 JVM 内在线用户；RabbitMQ 负责把业务事件送到各角色队列。
        sessions.put(session.getId(), new ClientSession(session, userId, role));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        sessions.remove(session.getId());
        session.close(CloseStatus.SERVER_ERROR);
    }

    public void sendToRoles(NotificationMessage message) {
        Set<String> targetRoles = new HashSet<>(RoleNormalizer.normalizeAll(message.getRoles()));
        sessions.values().forEach(client -> {
            // roles 为空时表示广播；正常业务通知会携带单个目标角色。
            if (targetRoles.isEmpty() || targetRoles.contains(client.role())) {
                send(client.session(), message);
            }
        });
    }

    private void send(WebSocketSession session, NotificationMessage message) {
        if (!session.isOpen()) {
            sessions.remove(session.getId());
            return;
        }
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(message)));
            }
        } catch (IOException ex) {
            sessions.remove(session.getId());
            log.warn("WebSocket notification send failed, session={}", session.getId(), ex);
        }
    }

    private record ClientSession(WebSocketSession session, Long userId, String role) {
    }
}

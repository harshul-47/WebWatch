package com.webwatch;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class MonitorEvents extends TextWebSocketHandler {
    private final Map<String,WebSocketSession> sessions=new ConcurrentHashMap<>();
    @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        if(session.getPrincipal()==null || sessions.size()>=100) { session.close(CloseStatus.POLICY_VIOLATION); return; }
        synchronized(sessions) {
            long count=sessions.values().stream().filter(s->s.getPrincipal().getName().equals(session.getPrincipal().getName())).count();
            if(count>=3) {session.close(CloseStatus.POLICY_VIOLATION);return;}
            sessions.put(session.getId(),session);
        }
        // No client messages required; the socket only signals that owned data changed.
    }
    @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status) {sessions.remove(session.getId());}
    @Override public void handleTransportError(WebSocketSession session,Throwable error) throws IOException {sessions.remove(session.getId());session.close();}
    @Override protected void handleTextMessage(WebSocketSession session,TextMessage message) throws IOException {session.close(CloseStatus.POLICY_VIOLATION);}
    public void changed(String email) {
        for(WebSocketSession s:sessions.values()) {
            if(s.getPrincipal()==null || !s.getPrincipal().getName().equals(email)) continue;
            try {synchronized(s){if(s.isOpen())s.sendMessage(new TextMessage("refresh"));}}
            catch(Exception ex){sessions.remove(s.getId());try{s.close();}catch(IOException ignored){}}
        }
    }
}

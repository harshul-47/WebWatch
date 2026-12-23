package com.webwatch;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {
    private final MonitorEvents handler;
    public WebSocketConfig(MonitorEvents handler){this.handler=handler;}
    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry){
        // Spring's same-origin default is deliberately retained. HTTP security requires a logged-in session.
        registry.addHandler(handler,"/ws/monitors");
    }
}

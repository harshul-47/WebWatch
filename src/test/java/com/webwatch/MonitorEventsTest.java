package com.webwatch;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.*;
import static org.mockito.Mockito.*;
class MonitorEventsTest {
 @Test void onlyNotifiesOwningAccount() throws Exception {
  MonitorEvents events=new MonitorEvents();
  WebSocketSession a=mock(WebSocketSession.class),b=mock(WebSocketSession.class);
  when(a.getId()).thenReturn("a");when(b.getId()).thenReturn("b");
  when(a.getPrincipal()).thenReturn(()->"a@example.com");when(b.getPrincipal()).thenReturn(()->"b@example.com");
  when(a.isOpen()).thenReturn(true);when(b.isOpen()).thenReturn(true);
  events.afterConnectionEstablished(a);events.afterConnectionEstablished(b);
  events.changed("a@example.com");
  verify(a).sendMessage(any(TextMessage.class));
  verify(b,never()).sendMessage(any());
 }
}

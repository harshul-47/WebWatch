package com.webwatch;

import org.junit.jupiter.api.Test;
import java.net.InetAddress;
import static org.junit.jupiter.api.Assertions.*;

class PublicHttpProbeTest {
    @Test void blocksReservedAddresses() throws Exception {
        for(String ip:new String[]{"127.0.0.1","10.1.2.3","192.168.1.2","169.254.169.254","100.64.0.1","198.18.0.1","203.0.113.1","::1","168.63.129.16"})
            assertFalse(PublicHttpProbe.isPublic(InetAddress.getByName(ip)),ip);
        assertTrue(PublicHttpProbe.isPublic(InetAddress.getByName("8.8.8.8")));
    }
    @Test void validatesUrl() {
        assertEquals("example.com",PublicHttpProbe.validate("https://example.com/health").getHost());
        for(String url:new String[]{"file:///etc/passwd","http://localhost/","https://example.com:8080","https://user:secret@example.com","https://example.com/?token=secret","https://example.com/#foo"})
            assertThrows(IllegalArgumentException.class,()->PublicHttpProbe.validate(url),url);
    }
}

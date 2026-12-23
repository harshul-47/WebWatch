package com.webwatch;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.HashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component @Order(Ordered.HIGHEST_PRECEDENCE+10)
public class AuthThrottle extends OncePerRequestFilter {
    private final HashMap<String,Integer> counts=new HashMap<>();
    private long window;
    private int total;
    private synchronized boolean allow(String ip) {
        long minute=System.currentTimeMillis()/60000;
        if(minute!=window) { window=minute; counts.clear(); total=0; }
        if(total>=40 || counts.getOrDefault(ip,0)>=8) return false;
        total++; counts.merge(ip,1,Integer::sum); return true;
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
        throws ServletException,IOException {
        if("POST".equals(req.getMethod()) && ("/api/login".equals(req.getServletPath()) || "/api/register".equals(req.getServletPath()))
                && !allow(req.getRemoteAddr())) {
            res.setStatus(429); res.setHeader("Retry-After","60"); return;
        }
        chain.doFilter(req,res);
    }
}

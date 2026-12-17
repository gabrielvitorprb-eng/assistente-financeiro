package com.gabriel.assistentefinanceiro.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
@RequiredArgsConstructor
@Slf4j
public class ServiceMonitoring extends OncePerRequestFilter {
    private final JdbcTemplate db;

    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String trace=UUID.randomUUID().toString();
        response.setHeader("X-Request-Id",trace);
        if("GET".equals(request.getMethod()) && "/healthz".equals(request.getRequestURI())){
            response.setHeader("Cache-Control","no-store");
            try {
                db.queryForObject("select 1 from finora_schema where arquivo='V4__muse.sql'",Integer.class);
                response.setStatus(204);
            } catch(org.springframework.dao.DataAccessException e){
                response.setStatus(503);
                log.warn("health_unavailable trace={}",trace);
            }
            return;
        }
        try {
            chain.doFilter(request,response);
        } finally {
            if(response.getStatus()>=500 || response.getStatus()==429)
                log.warn("request_failed trace={} status={} route={}",trace,response.getStatus(),
                        request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        }
    }
}

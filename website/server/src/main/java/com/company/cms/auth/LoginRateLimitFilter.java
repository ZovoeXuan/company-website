package com.company.cms.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * 登录前置限流检查。仅注册在 Spring Security 过滤链内（位于 SecurityHeaders 之后、
 * UsernamePasswordAuthenticationFilter 之前），锁定期间直接返回 429，不再比对密码。
 */
@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/admin/auth/login";

    private final LoginRateLimiter rateLimiter;
    private final JsonResponseWriter writer;

    public LoginRateLimitFilter(LoginRateLimiter rateLimiter, JsonResponseWriter writer) {
        this.rateLimiter = rateLimiter;
        this.writer = writer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && LOGIN_PATH.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Optional<Duration> locked = rateLimiter.lockedFor(
                request.getParameter("username"), request.getRemoteAddr());
        if (locked.isPresent()) {
            long seconds = Math.max(1, locked.get().toSeconds());
            writer.writeRetryAfter(response, request, seconds);
            return;
        }
        filterChain.doFilter(request, response);
    }
}

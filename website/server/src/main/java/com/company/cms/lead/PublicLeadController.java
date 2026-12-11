package com.company.cms.lead;

import com.company.cms.common.ApiException;
import com.company.cms.common.ApiResponse;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 公开咨询提交（唯一排除 CSRF 的公开写入口，执行 Origin 白名单检查，见 §9.3 & A11）。
 */
@RestController
@RequestMapping("/api/public")
public class PublicLeadController {

    private final LeadService leadService;
    private final Set<String> allowedOrigins;

    public PublicLeadController(LeadService leadService,
                                @Value("${cms.security.allowed-origins:}") String allowedOriginsCsv) {
        this.leadService = leadService;
        this.allowedOrigins = Arrays.stream((allowedOriginsCsv == null ? "" : allowedOriginsCsv).split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    public record SmsCodeRequest(String phone) {
    }

    @PostMapping("/leads/sms-code")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sendSmsCode(
            @RequestBody SmsCodeRequest body,
            HttpServletRequest request) {
        verifyOrigin(request);
        Map<String, Object> result = leadService.sendSmsCode(
                body == null ? null : body.phone(), request.getRemoteAddr());
        return ResponseEntity.status(200)
                .body(ApiResponse.ok(result, RequestIdFilter.currentId(request)));
    }

    @PostMapping("/leads")
    public ResponseEntity<ApiResponse<LeadSubmitResponse>> submit(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody LeadSubmitRequest body,
            HttpServletRequest request) {
        verifyOrigin(request);
        LeadSubmitResponse result = leadService.submit(body, idempotencyKey, request.getRemoteAddr());
        return ResponseEntity.status(200)
                .body(ApiResponse.ok(result, RequestIdFilter.currentId(request)));
    }

    private void verifyOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null || origin.isBlank()) {
            return;
        }
        String normalized = origin.trim().toLowerCase(Locale.ROOT);
        if ("null".equals(normalized)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "非法的请求来源");
        }
        URI originUri;
        try {
            originUri = URI.create(normalized);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.FORBIDDEN, "非法的请求来源");
        }
        String host = originUri.getHost();
        if (host == null || host.isBlank()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "非法的请求来源");
        }
        if (!allowedOrigins.isEmpty()) {
            if (!allowedOrigins.contains(normalized)) {
                throw new ApiException(ErrorCode.FORBIDDEN, "非法的请求来源");
            }
            return;
        }
        // 未显式配置白名单时，允许同主机名（兼容 Vite dev 代理与同源 Nginx 反代）
        String serverHost = request.getServerName();
        boolean sameHost = host.equalsIgnoreCase(serverHost)
                || (isLocalhost(host) && isLocalhost(serverHost));
        if (!sameHost) {
            throw new ApiException(ErrorCode.FORBIDDEN, "非法的请求来源");
        }
    }

    private boolean isLocalhost(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "::1".equals(host);
    }
}

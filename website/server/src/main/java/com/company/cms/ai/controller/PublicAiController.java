package com.company.cms.ai.controller;

import com.company.cms.ai.dto.AiChatStreamRequest;
import com.company.cms.ai.dto.AiFeedbackRequest;
import com.company.cms.ai.service.AiAgentConfigService;
import com.company.cms.ai.service.AiChatService;
import com.company.cms.common.ApiResponse;
import com.company.cms.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/public/ai")
public class PublicAiController {

    private final AiAgentConfigService configService;
    private final AiChatService chatService;

    public PublicAiController(AiAgentConfigService configService, AiChatService chatService) {
        this.configService = configService;
        this.chatService = chatService;
    }

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> config(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(configService.publicConfig(), RequestIdFilter.currentId(request)));
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody AiChatStreamRequest body, HttpServletRequest request) {
        return chatService.streamPublicChat(body, request.getRemoteAddr());
    }

    @PostMapping("/feedback")
    public ApiResponse<Void> feedback(@RequestBody AiFeedbackRequest body, HttpServletRequest request) {
        chatService.submitFeedback(body);
        return ApiResponse.ok(null, RequestIdFilter.currentId(request));
    }

    @PostMapping("/asr")
    public ResponseEntity<ApiResponse<Map<String, Object>>> asr(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(new ApiResponse<>(
                        "NOT_IMPLEMENTED",
                        "语音转文字服务端接口将于二期接入科大讯飞，当前请使用浏览器原生语音输入或文字提问。",
                        Map.of("provider", "xunfei-pending"),
                        null,
                        RequestIdFilter.currentId(request)
                ));
    }
}

package com.company.cms.ai.controller;

import com.company.cms.ai.dto.AiConfigDraftRequest;
import com.company.cms.ai.dto.AiConfigPublishRequest;
import com.company.cms.ai.dto.AiDocumentRequest;
import com.company.cms.ai.dto.AiPlaygroundRequest;
import com.company.cms.ai.dto.AiToFaqRequest;
import com.company.cms.ai.service.AiAgentConfigService;
import com.company.cms.ai.service.AiChatService;
import com.company.cms.ai.service.AiProtocolClient;
import com.company.cms.ai.service.CmsKnowledgeSyncService;
import com.company.cms.ai.service.KbDocumentService;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiResponse;
import com.company.cms.common.PageQuery;
import com.company.cms.common.PageResult;
import com.company.cms.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/ai")
public class AdminAiController {

    private final AiAgentConfigService configService;
    private final KbDocumentService documentService;
    private final CmsKnowledgeSyncService syncService;
    private final AiChatService chatService;

    public AdminAiController(AiAgentConfigService configService,
                             KbDocumentService documentService,
                             CmsKnowledgeSyncService syncService,
                             AiChatService chatService) {
        this.configService = configService;
        this.documentService = documentService;
        this.syncService = syncService;
        this.chatService = chatService;
    }

    // ---------- 智能体配置 ----------

    @GetMapping("/readiness")
    public ApiResponse<Map<String, Object>> getReadiness(HttpServletRequest request) {
        return ApiResponse.ok(configService.readinessView(), RequestIdFilter.currentId(request));
    }

    @GetMapping("/config")
    public ApiResponse<Map<String, Object>> getConfig(HttpServletRequest request) {
        return ApiResponse.ok(configService.adminView(), RequestIdFilter.currentId(request));
    }

    @PutMapping("/config/draft")
    public ApiResponse<Map<String, Object>> saveDraft(@RequestBody AiConfigDraftRequest body,
                                                      @AuthenticationPrincipal CmsPrincipal actor,
                                                      HttpServletRequest request) {
        return ApiResponse.ok(configService.saveDraft(body.draft(), body.expectedLockVersion(), actor),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/config/publish")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> publish(@RequestBody AiConfigPublishRequest body,
                                                    @AuthenticationPrincipal CmsPrincipal actor,
                                                    HttpServletRequest request) {
        return ApiResponse.ok(configService.publish(body.expectedLockVersion(), body.expectedDraftVersion(), actor),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/config/test-connection")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AiProtocolClient.TestResult> testConnection(HttpServletRequest request) {
        return ApiResponse.ok(configService.testConnection(), RequestIdFilter.currentId(request));
    }

    // ---------- 知识库文档 ----------

    @GetMapping("/documents")
    public ApiResponse<PageResult<Map<String, Object>>> listDocuments(
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) String categoryTag,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            HttpServletRequest request) {
        return ApiResponse.ok(
                documentService.list(docType, categoryTag, enabled, keyword, PageQuery.of(page, pageSize, 20)),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/documents")
    public ApiResponse<Map<String, Object>> createDocument(@RequestBody AiDocumentRequest body,
                                                           @AuthenticationPrincipal CmsPrincipal actor,
                                                           HttpServletRequest request) {
        return ApiResponse.ok(documentService.create(body, actor), RequestIdFilter.currentId(request));
    }

    @GetMapping("/documents/{id}")
    public ApiResponse<Map<String, Object>> getDocument(@PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(documentService.detail(id), RequestIdFilter.currentId(request));
    }

    @PutMapping("/documents/{id}")
    public ApiResponse<Map<String, Object>> updateDocument(@PathVariable long id,
                                                           @RequestBody AiDocumentRequest body,
                                                           @AuthenticationPrincipal CmsPrincipal actor,
                                                           HttpServletRequest request) {
        return ApiResponse.ok(documentService.update(id, body, actor), RequestIdFilter.currentId(request));
    }

    @DeleteMapping("/documents/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteDocument(@PathVariable long id,
                                            @AuthenticationPrincipal CmsPrincipal actor,
                                            HttpServletRequest request) {
        documentService.delete(id, actor);
        return ApiResponse.ok(null, RequestIdFilter.currentId(request));
    }

    @PostMapping("/documents/import")
    public ApiResponse<Map<String, Object>> importDocument(@RequestParam("file") MultipartFile file,
                                                           @RequestParam(required = false) String categoryTag,
                                                           @AuthenticationPrincipal CmsPrincipal actor,
                                                           HttpServletRequest request) {
        return ApiResponse.ok(documentService.importFile(file, categoryTag, actor),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/documents/sync-cms")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> syncCms(@AuthenticationPrincipal CmsPrincipal actor,
                                                    HttpServletRequest request) {
        return ApiResponse.ok(syncService.syncAll(actor), RequestIdFilter.currentId(request));
    }

    @GetMapping("/documents/{id}/chunks")
    public ApiResponse<List<Map<String, Object>>> listChunks(@PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(documentService.listChunks(id), RequestIdFilter.currentId(request));
    }

    // ---------- 调教测试台 ----------

    @PostMapping("/playground/test")
    public ApiResponse<Map<String, Object>> playground(@RequestBody AiPlaygroundRequest body,
                                                       HttpServletRequest request) {
        return ApiResponse.ok(chatService.playgroundTest(body), RequestIdFilter.currentId(request));
    }

    // ---------- 访客需求池（仅 ADMIN） ----------

    @GetMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResult<Map<String, Object>>> listLogs(
            @RequestParam(required = false) String hitStatus,
            @RequestParam(required = false) String feedback,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            HttpServletRequest request) {
        LocalDateTime fromTime = parseDateStart(from);
        LocalDateTime toTime = parseDateEnd(to);
        return ApiResponse.ok(
                chatService.listLogs(hitStatus, feedback, keyword, fromTime, toTime, PageQuery.of(page, pageSize, 20)),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/logs/{id}/to-faq")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> toFaq(@PathVariable long id,
                                                  @RequestBody(required = false) AiToFaqRequest body,
                                                  @AuthenticationPrincipal CmsPrincipal actor,
                                                  HttpServletRequest request) {
        return ApiResponse.ok(chatService.convertLogToFaq(id, body, actor), RequestIdFilter.currentId(request));
    }

    private static LocalDateTime parseDateStart(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.substring(0, 10)).atStartOfDay();
        } catch (Exception ex) {
            return null;
        }
    }

    private static LocalDateTime parseDateEnd(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.substring(0, 10)).atTime(23, 59, 59, 999_000_000);
        } catch (Exception ex) {
            return null;
        }
    }
}

package com.company.cms.ai.controller;

import com.company.cms.ai.dto.AiProviderProbeRequest;
import com.company.cms.ai.dto.AiProviderRequest;
import com.company.cms.ai.service.AiModelProviderService;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiResponse;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/ai/providers")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAiProviderController {

    private final AiModelProviderService providerService;

    public AdminAiProviderController(AiModelProviderService providerService) {
        this.providerService = providerService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(HttpServletRequest request) {
        return ApiResponse.ok(providerService.listAll(), RequestIdFilter.currentId(request));
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> create(@RequestBody AiProviderRequest body,
                                                   @AuthenticationPrincipal CmsPrincipal actor,
                                                   HttpServletRequest request) {
        return ApiResponse.ok(providerService.create(body, actor), RequestIdFilter.currentId(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable long id,
                                                   @RequestBody AiProviderRequest body,
                                                   @AuthenticationPrincipal CmsPrincipal actor,
                                                   HttpServletRequest request) {
        return ApiResponse.ok(providerService.update(id, body, actor), RequestIdFilter.currentId(request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id,
                                    @AuthenticationPrincipal CmsPrincipal actor,
                                    HttpServletRequest request) {
        providerService.delete(id, actor);
        return ApiResponse.ok(null, RequestIdFilter.currentId(request));
    }

    @PostMapping("/{id}/activate")
    public ApiResponse<Map<String, Object>> activate(@PathVariable long id,
                                                     @AuthenticationPrincipal CmsPrincipal actor,
                                                     HttpServletRequest request) {
        return ApiResponse.ok(providerService.activate(id, actor), RequestIdFilter.currentId(request));
    }

    @PostMapping("/fetch-models")
    public ApiResponse<Map<String, Object>> fetchModels(@RequestBody AiProviderProbeRequest body,
                                                        HttpServletRequest request) {
        return ApiResponse.ok(providerService.fetchModels(body), RequestIdFilter.currentId(request));
    }

    @PostMapping("/test-speed")
    public ApiResponse<Map<String, Object>> testSpeed(@RequestBody AiProviderProbeRequest body,
                                                      HttpServletRequest request) {
        return ApiResponse.ok(providerService.testSpeed(body), RequestIdFilter.currentId(request));
    }
}

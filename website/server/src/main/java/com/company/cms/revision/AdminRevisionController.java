package com.company.cms.revision;

import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiResponse;
import com.company.cms.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminRevisionController {

    private final RevisionService revisionService;

    public AdminRevisionController(RevisionService revisionService) {
        this.revisionService = revisionService;
    }

    @GetMapping("/drafts")
    public ApiResponse<Map<String, Object>> drafts(HttpServletRequest request) {
        return ApiResponse.ok(revisionService.listAllDrafts(), RequestIdFilter.currentId(request));
    }

    @GetMapping("/revisions")
    public ApiResponse<Map<String, Object>> list(
            @RequestParam String targetKind,
            @RequestParam(required = false) String targetKey,
            @RequestParam(required = false) Long targetId,
            HttpServletRequest request) {
        return ApiResponse.ok(revisionService.listRevisions(targetKind, targetKey, targetId),
                RequestIdFilter.currentId(request));
    }

    @PostMapping("/revisions/{id}/restore")
    public ApiResponse<Map<String, Object>> restore(
            @PathVariable long id,
            @RequestParam(defaultValue = "false") boolean publish,
            @AuthenticationPrincipal CmsPrincipal actor,
            HttpServletRequest request) {
        return ApiResponse.ok(revisionService.restoreRevision(id, publish, actor),
                RequestIdFilter.currentId(request));
    }
}

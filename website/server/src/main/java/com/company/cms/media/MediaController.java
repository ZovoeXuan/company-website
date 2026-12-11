package com.company.cms.media;

import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiResponse;
import com.company.cms.common.PageQuery;
import com.company.cms.common.RequestIdFilter;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/media")
public class MediaController {

    private final MediaService mediaService;
    private final MediaRefRepository refRepository;
    private final SiteConfigRepository siteConfigs;
    private final ContentRepository contents;

    public MediaController(MediaService mediaService, MediaRefRepository refRepository,
                           SiteConfigRepository siteConfigs, ContentRepository contents) {
        this.mediaService = mediaService;
        this.refRepository = refRepository;
        this.siteConfigs = siteConfigs;
        this.contents = contents;
    }

    @PostMapping
    public ApiResponse<MediaItem> upload(@RequestParam("file") MultipartFile file,
                                         @AuthenticationPrincipal CmsPrincipal actor,
                                         HttpServletRequest request) {
        return ApiResponse.ok(mediaService.upload(file, actor), RequestIdFilter.currentId(request));
    }

    @GetMapping
    public ApiResponse<MediaService.MediaPage> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean referenced,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            HttpServletRequest request) {
        PageQuery query = PageQuery.of(page, pageSize, 24);
        return ApiResponse.ok(mediaService.list(keyword, referenced, type, query.page(), query.pageSize()),
                RequestIdFilter.currentId(request));
    }

    @GetMapping("/{id}")
    public ApiResponse<MediaItem> detail(@PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(mediaService.item(id), RequestIdFilter.currentId(request));
    }

    @GetMapping("/{id}/file")
    public void file(@PathVariable long id,
                     @RequestHeader(value = "Range", required = false) String range,
                     HttpServletResponse response) throws IOException {
        MediaService.StoredFile file = mediaService.load(id);
        MediaHttp.write(response, file, range, CacheControl.noStore().getHeaderValue(), true);
    }

    @GetMapping("/{id}/references")
    public ApiResponse<List<Map<String, Object>>> references(@PathVariable long id,
                                                             HttpServletRequest request) {
        List<Map<String, Object>> data = refRepository.findByMedia(id).stream()
                .map(ref -> {
                    String sourceTitle;
                    String adminPath = "";
                    if ("CONFIG".equals(ref.sourceKind())) {
                        var cfgOpt = siteConfigs.findById(ref.sourceId());
                        if (cfgOpt.isPresent()) {
                            SiteConfigKey key = cfgOpt.get().key();
                            String fp = ref.fieldPath() == null ? "" : ref.fieldPath();
                            switch (key) {
                                case HOME -> {
                                    sourceTitle = "官网首页";
                                    if (fp.startsWith("hero")) adminPath = "/home?tab=hero";
                                    else if (fp.startsWith("services")) adminPath = "/home?tab=services";
                                    else if (fp.startsWith("features")) adminPath = "/home?tab=features";
                                    else adminPath = "/home";
                                }
                                case SITE -> {
                                    if (fp.startsWith("servicePages")) {
                                        sourceTitle = "数字供应链专题页";
                                        adminPath = "/pages/services";
                                    } else if (fp.startsWith("customerStories")) {
                                        sourceTitle = "客户成功故事";
                                        adminPath = "/settings/site?tab=customerStories";
                                    } else if (fp.startsWith("pageHeroes") || fp.startsWith("productsPage")) {
                                        sourceTitle = "栏目首屏横幅";
                                        adminPath = "/settings/site?tab=pageHeroes";
                                    } else {
                                        sourceTitle = "品牌标识与页脚";
                                        adminPath = "/settings/site?tab=basic";
                                    }
                                }
                                case NAVIGATION -> {
                                    sourceTitle = "顶栏导航与下拉菜单";
                                    adminPath = "/settings/navigation";
                                }
                                case ABOUT -> {
                                    sourceTitle = "关于我们";
                                    if (fp.startsWith("offices")) adminPath = "/pages/about?tab=offices";
                                    else if (fp.startsWith("qualifications") || fp.startsWith("certificates")) adminPath = "/pages/about?tab=qualifications";
                                    else adminPath = "/pages/about?tab=basic";
                                }
                                case CONTACT -> {
                                    sourceTitle = "联系我们与在线留资";
                                    adminPath = "/pages/contact";
                                }
                                case PRIVACY -> {
                                    sourceTitle = "隐私说明协议";
                                    adminPath = "/pages/privacy";
                                }
                                default -> {
                                    sourceTitle = "站点配置：" + key.name();
                                    adminPath = "/settings/site";
                                }
                            }
                        } else {
                            sourceTitle = "站点配置 #" + ref.sourceId();
                            adminPath = "/settings/site";
                        }
                    } else {
                        var contentOpt = contents.findById(ref.sourceId());
                        if (contentOpt.isPresent()) {
                            ContentRow row = contentOpt.get();
                            String dTitle = row.draft() != null && row.draft().get("title") != null
                                    ? row.draft().get("title").asString().trim()
                                    : "";
                            sourceTitle = !dTitle.isBlank() ? dTitle
                                    : (row.publishedTitle() != null ? row.publishedTitle() : ("内容 #" + row.id()));
                            String slug = switch (row.contentType()) {
                                case PRODUCT -> "products";
                                case SOLUTION -> "solutions";
                                case CASE -> "cases";
                                case NEWS -> "news";
                                case CUSTOMER -> "customers";
                            };
                            adminPath = "/contents/" + slug + "/" + row.id() + "/edit";
                        } else {
                            sourceTitle = "内容 #" + ref.sourceId();
                        }
                    }
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("sourceKind", ref.sourceKind());
                    item.put("sourceId", String.valueOf(ref.sourceId()));
                    item.put("sourceTitle", sourceTitle);
                    item.put("stage", ref.stage());
                    item.put("fieldPath", ref.fieldPath());
                    item.put("adminPath", adminPath);
                    return item;
                })
                .toList();
        return ApiResponse.ok(data, RequestIdFilter.currentId(request));
    }

    public record BatchDeleteRequest(List<Long> ids) {
    }

    public record CleanupResult(int deletedCount) {
    }

    @PostMapping("/batch-delete")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CleanupResult> batchDelete(@RequestBody(required = false) BatchDeleteRequest body,
                                                  @AuthenticationPrincipal CmsPrincipal actor,
                                                  HttpServletRequest request) {
        int deleted = mediaService.batchDelete(body != null ? body.ids() : List.of(), actor);
        return ApiResponse.ok(new CleanupResult(deleted), RequestIdFilter.currentId(request));
    }

    @PostMapping("/cleanup-unreferenced")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CleanupResult> cleanupUnreferenced(@AuthenticationPrincipal CmsPrincipal actor,
                                                          HttpServletRequest request) {
        int deleted = mediaService.cleanupUnreferenced(actor);
        return ApiResponse.ok(new CleanupResult(deleted), RequestIdFilter.currentId(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable long id,
                                    @AuthenticationPrincipal CmsPrincipal actor,
                                    HttpServletRequest request) {
        mediaService.delete(id, actor);
        return ApiResponse.ok(null, RequestIdFilter.currentId(request));
    }
}

package com.company.cms.site;

import com.company.cms.common.ApiResponse;
import com.company.cms.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 配置草稿预览：与内容预览一样需要后台会话，不产生任何免登录地址。
 */
@RestController
@RequestMapping("/api/admin/preview")
public class AdminSitePreviewController {

    private final HomeAggregateService homeAggregate;
    private final SiteConfigService siteConfigService;

    public AdminSitePreviewController(HomeAggregateService homeAggregate,
                                      SiteConfigService siteConfigService) {
        this.homeAggregate = homeAggregate;
        this.siteConfigService = siteConfigService;
    }

    @GetMapping("/home")
    public ApiResponse<Map<String, Object>> home(HttpServletRequest request) {
        return ApiResponse.ok(homeAggregate.previewHome(), RequestIdFilter.currentId(request));
    }

    @GetMapping("/site-config")
    public ApiResponse<Map<String, Object>> siteConfig(HttpServletRequest request) {
        return ApiResponse.ok(siteConfigService.previewSiteConfig(), RequestIdFilter.currentId(request));
    }

    @GetMapping("/service-pages/{slug}")
    public ApiResponse<Map<String, Object>> servicePage(@PathVariable String slug, HttpServletRequest request) {
        return ApiResponse.ok(siteConfigService.previewServicePage(slug), RequestIdFilter.currentId(request));
    }

    @GetMapping("/configs/{key}")
    public ApiResponse<Map<String, Object>> config(@PathVariable String key, HttpServletRequest request) {
        SiteConfigKey configKey = SiteConfigKey.parse(key);
        if (configKey == SiteConfigKey.HOME) {
            return ApiResponse.ok(homeAggregate.previewHome(), RequestIdFilter.currentId(request));
        }
        return ApiResponse.ok(siteConfigService.previewConfig(configKey), RequestIdFilter.currentId(request));
    }
}

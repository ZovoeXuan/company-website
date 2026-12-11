package com.company.cms.site;

import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.HtmlSanitizer;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.content.JsonRefs;
import com.company.cms.content.PublicationStatus;
import com.company.cms.media.MediaRow;
import com.company.cms.media.MediaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SiteConfigValidatorTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private MediaService mediaService;
    private ContentRepository contentRepository;
    private SiteConfigValidator validator;

    @BeforeEach
    void setUp() {
        mediaService = mock(MediaService.class);
        contentRepository = mock(ContentRepository.class);
        when(mediaService.require(anyLong())).thenAnswer(inv -> {
            long id = inv.getArgument(0);
            if (id == 999L) {
                throw ApiException.notFound("素材不存在");
            }
            if (id == 888L) {
                return new MediaRow(id, id + ".mp4", "demo.mp4", "mp4", "video/mp4", "VIDEO",
                        20480, 1920, 1080, 12, LocalDateTime.now());
            }
            return new MediaRow(id, id + ".png", "img.png", "png", "image/png", "IMAGE",
                    1024, 1920, 800, null, LocalDateTime.now());
        });
        when(contentRepository.findPublishedById(anyLong())).thenReturn(Optional.empty());
        when(contentRepository.findPublishedByIds(anyCollection())).thenReturn(List.of());

        LinkResolver links = new LinkResolver(mapper, contentRepository);
        validator = new SiteConfigValidator(mapper, new HtmlSanitizer(), links, mediaService, contentRepository);
    }

    @Test
    void rejectsDangerousUrlsAndInvalidColorsAcrossConfigs() throws Exception {
        JsonNode badSite = mapper.readTree("""
                {
                  "siteName": "示例公司",
                  "copyrightText": "© 示例公司",
                  "icpUrl": "javascript:alert(1)",
                  "pageHeroes": {
                    "cases": { "bgImage": "javascript:alert(2)" }
                  }
                }
                """);
        ApiException siteEx = assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badSite));
        assertEquals(ErrorCode.VALIDATION_ERROR, siteEx.code());

        JsonNode badNav = mapper.readTree("""
                {
                  "items": [{ "label": "首页", "link": { "type": "PAGE", "pageCode": "HOME" } }],
                  "megaColumns": [{
                    "title": "产品",
                    "items": [{ "label": "项1", "path": "javascript:evil()", "videoUrl": "data:text/html,x" }]
                  }]
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.NAVIGATION, badNav));

        JsonNode badHome = mapper.readTree("""
                {
                  "hero": {
                    "items": [{
                      "title": "主标题",
                      "titleColor": "red;background:url(javascript:alert(1))",
                      "desktopMediaId": 10
                    }]
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.HOME, badHome));
    }

    @Test
    void enforcesContactDefaultsAndAboutBodySanitization() throws Exception {
        JsonNode contact = validator.validate(SiteConfigKey.CONTACT, mapper.readTree("""
                {
                  "phone": "400-800-1234",
                  "serviceHours": "周一至周五 09:00-18:00"
                }
                """));
        assertFalse(contact.get("formEnabled").asBoolean());
        assertFalse(contact.get("smsVerifyEnabled").asBoolean());
        assertEquals("周一至周五 09:00-18:00", contact.get("serviceHours").asString());
        assertEquals("周一至周五 09:00-18:00", contact.get("hours").asString());

        JsonNode about = validator.validate(SiteConfigKey.ABOUT, mapper.readTree("""
                {
                  "title": "关于我们",
                  "coverMediaId": 12,
                  "intro": "专注工业软件研发",
                  "bodyHtml": "<p>正文</p><script>alert(1)</script><img data-media-id='15' src='https://evil.test/x.png'>",
                  "seo": { "title": "关于我们 - 示例", "description": "企业简介" }
                }
                """));
        assertEquals("关于我们", about.get("title").asString());
        assertEquals(12L, about.get("coverMediaId").asLong());
        assertTrue(about.get("bodyHtml").asString().contains("/api/public/media/15"));
        assertFalse(about.get("bodyHtml").asString().contains("<script>"));
        assertEquals("关于我们 - 示例", about.get("seo").get("title").asString());
    }

    @Test
    void enforcesHomeNewsDefaultAndPublishRules() throws Exception {
        // HOME.news.mode defaults to SELECTED, and consultation rejects EXTERNAL links
        JsonNode invalidConsultation = mapper.readTree("""
                {
                  "hero": { "items": [{ "title": "主标题", "desktopMediaId": 10 }] },
                  "consultation": {
                    "enabled": true,
                    "title": "预约演示",
                    "buttonText": "联系",
                    "link": { "type": "EXTERNAL", "url": "https://example.com" }
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.HOME, invalidConsultation));

        JsonNode validHomeDraft = validator.validate(SiteConfigKey.HOME, mapper.readTree("""
                {
                  "hero": {
                    "items": [{
                      "enabled": true,
                      "title": "工业物联平台",
                      "titleColor": "#2563eb",
                      "desktopMediaId": 10,
                      "buttonText": "了解产品",
                      "link": { "type": "PAGE", "pageCode": "PRODUCTS" }
                    }]
                  },
                  "services": {
                    "enabled": true,
                    "groups": [{
                      "title": "核心产品",
                      "contentType": "PRODUCT",
                      "contentIds": [101]
                    }]
                  },
                  "news": { "enabled": true },
                  "consultation": {
                    "enabled": true,
                    "title": "联系我们",
                    "buttonText": "立即咨询",
                    "link": { "type": "CONSULT" }
                  }
                }
                """));
        assertEquals("SELECTED", validHomeDraft.get("news").get("mode").asString());

        // Without published product #101, publish validation must fail
        assertThrows(ApiException.class, () -> validator.validateForPublish(SiteConfigKey.HOME, validHomeDraft));

        // Once product #101 is published, publish validation succeeds
        ContentRow publishedProduct = new ContentRow(101L, ContentType.PRODUCT, mapper.createObjectNode(),
                mapper.createObjectNode(), PublicationStatus.PUBLISHED, 1, 1, 0,
                "产品A", null, 100, null, LocalDateTime.now(), LocalDateTime.now(), false);
        when(contentRepository.findPublishedByIds(anyCollection())).thenReturn(List.of(publishedProduct));
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.HOME, validHomeDraft));

        // Unpaired buttonText without link must fail publish validation
        JsonNode unpairedHero = validator.validate(SiteConfigKey.HOME, mapper.readTree("""
                {
                  "hero": {
                    "items": [{
                      "enabled": true,
                      "title": "主标题",
                      "desktopMediaId": 10,
                      "buttonText": "点我"
                    }]
                  }
                }
                """));
        assertThrows(ApiException.class, () -> validator.validateForPublish(SiteConfigKey.HOME, unpairedHero));
    }

    @Test
    void rejectsLeafNavigationWithNoneLinkOnPublish() throws Exception {
        JsonNode nav = validator.validate(SiteConfigKey.NAVIGATION, mapper.readTree("""
                {
                  "items": [{
                    "label": "空菜单",
                    "enabled": true,
                    "link": { "type": "NONE" },
                    "children": []
                  }]
                }
                """));
        assertThrows(ApiException.class, () -> validator.validateForPublish(SiteConfigKey.NAVIGATION, nav));
    }

    @Test
    void supportsMegaColumnUrlsServicePageCodesAndHoverMegaTriggerOnPublish() throws Exception {
        JsonNode validNav = validator.validate(SiteConfigKey.NAVIGATION, mapper.readTree("""
                {
                  "items": [
                    { "label": "首页", "enabled": true, "sortOrder": 10, "link": { "type": "PAGE", "pageCode": "HOME" }, "children": [] },
                    { "label": "数字供应链服务", "enabled": true, "sortOrder": 20, "link": { "type": "NONE" }, "children": [] },
                    { "label": "专题直达", "enabled": true, "sortOrder": 30, "link": { "type": "PAGE", "pageCode": "SERVICE_SUPPLY_CHAIN" }, "children": [] }
                  ],
                  "megaColumns": [
                    {
                      "title": "打造数字供应链体系",
                      "url": "/services/supply-chain",
                      "items": [
                        { "label": "顶层方案设计", "path": "/services/top-design", "tag": "", "isVideo": false },
                        { "label": "端到端落地实施", "path": "/services/paperless", "tag": "", "isVideo": false }
                      ]
                    }
                  ]
                }
                """));
        assertEquals("/services/supply-chain", validNav.get("megaColumns").get(0).get("url").asString());
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.NAVIGATION, validNav));

        JsonNode badMegaUrl = mapper.readTree("""
                {
                  "items": [{ "label": "首页", "link": { "type": "PAGE", "pageCode": "HOME" } }],
                  "megaColumns": [{
                    "title": "异常列",
                    "url": "javascript:alert(1)",
                    "items": [{ "label": "子项", "path": "/services/top-design" }]
                  }]
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.NAVIGATION, badMegaUrl));
    }

    @Test
    void supportsFourHomeServiceCardsAndFeatureSlides() throws Exception {
        JsonNode validHome = validator.validate(SiteConfigKey.HOME, mapper.readTree("""
                {
                  "hero": {
                    "items": [{
                      "enabled": true,
                      "title": "智能物联平台",
                      "desktopMediaId": 10
                    }]
                  },
                  "services": {
                    "enabled": true,
                    "title": "核心产品",
                    "groups": [
                      { "title": "设备接入", "description": "设备接入说明", "contentType": "PRODUCT", "contentIds": [] },
                      { "title": "健康与能源", "description": "能效管控说明", "contentType": "PRODUCT", "contentIds": [] },
                      { "title": "智能安全运营", "description": "安全风控说明", "contentType": "SOLUTION", "contentIds": [] },
                      { "title": "全链路数智协同", "description": "协同平台说明", "contentType": "SOLUTION", "contentIds": [] }
                    ]
                  },
                  "features": {
                    "enabled": true,
                    "items": [{
                      "title": "打造数字供应链体系",
                      "description": "端到端数字供应链服务介绍",
                      "buttonText": "了解更多",
                      "imageMediaId": 12,
                      "imageUrl": "/images/hm2-slide-1.jpg",
                      "link": { "type": "PAGE", "pageCode": "SERVICE_SUPPLY_CHAIN" }
                    }]
                  }
                }
                """));
        assertEquals(4, validHome.get("services").get("groups").size());
        assertEquals("打造数字供应链体系", validHome.get("features").get("items").get(0).get("title").asString());
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.HOME, validHome));

        JsonNode fiveGroupsHome = mapper.readTree("""
                {
                  "hero": { "items": [{ "title": "T", "desktopMediaId": 10 }] },
                  "services": {
                    "groups": [
                      { "title": "1" }, { "title": "2" }, { "title": "3" }, { "title": "4" }, { "title": "5" }
                    ]
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.HOME, fiveGroupsHome));

        JsonNode badFeatureUrl = mapper.readTree("""
                {
                  "hero": { "items": [{ "title": "T", "desktopMediaId": 10 }] },
                  "features": {
                    "items": [{ "title": "Bad", "imageUrl": "javascript:alert(1)" }]
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.HOME, badFeatureUrl));
    }

    @Test
    void supportsAboutCertificatesWelfareJobsAndHrEmail() throws Exception {
        JsonNode validAbout = validator.validate(SiteConfigKey.ABOUT, mapper.readTree("""
                {
                  "title": "关于我们",
                  "heroTitle": "前沿科技与产业深度融合",
                  "intro": "鑫链科技简介",
                  "introImage": "/images/hm2-slide-3.jpg",
                  "vision": "成为领先的产业物联网与数字供应链服务提供商",
                  "mission": "科技赋能产业",
                  "values": [{ "title": "客户第一" }, { "title": "务实创新" }],
                  "certificates": [
                    { "category": "发明专利证书", "title": "边缘感知系统", "code": "ZL 2022 1 0864219.X", "mediaId": 12 }
                  ],
                  "offices": [
                    { "city": "珠海总部", "phone": "400-886-9688", "address": "高新区", "image": "/images/hm2-slide-3.jpg", "mapX": 68, "mapY": 81 }
                  ],
                  "hrEmail": "hr@xinlian-tech.com",
                  "welfareItems": [
                    { "key": "salary", "title": "薪酬及五险一金" }
                  ],
                  "jobOpenings": [
                    {
                      "key": "java",
                      "title": "高级 Java 开发工程师",
                      "location": "珠海 / 上海",
                      "duties": ["负责数字供应链平台研发"],
                      "requirements": ["5年以上 Java 研发经验"]
                    }
                  ]
                }
                """));
        assertEquals(1, validAbout.get("certificates").size());
        assertEquals("/api/public/media/12", validAbout.get("certificates").get(0).get("imageUrl").asString());
        assertEquals("hr@xinlian-tech.com", validAbout.get("hrEmail").asString());
        assertEquals(1, validAbout.get("welfareItems").size());
        assertEquals(1, validAbout.get("jobOpenings").size());
        assertEquals("/images/hm2-slide-3.jpg", validAbout.get("offices").get(0).get("image").asString());
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.ABOUT, validAbout));

        JsonNode badAboutEmail = mapper.readTree("""
                {
                  "title": "关于我们",
                  "intro": "简介",
                  "hrEmail": "not-an-email"
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.ABOUT, badAboutEmail));
    }

    @Test
    void supportsSiteCustomerStories() throws Exception {
        JsonNode validSite = validator.validate(SiteConfigKey.SITE, mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "customerStories": [
                    {
                      "quote": "与鑫链科技的合作，对公司各项经营指标都有显著提升。",
                      "author": "张太喜 双汇物流董事长",
                      "company": "双汇物流",
                      "logoText": "双汇物流",
                      "coverMediaId": 12,
                      "videoUrl": "https://v.qq.com/"
                    },
                    {
                      "quote": "数字化之后，一个往返我们就知道利润了。",
                      "author": "赵春波 滨拓物流总经理",
                      "company": "滨拓物流",
                      "logoText": "滨拓物流",
                      "coverUrl": "/images/factory.jpg",
                      "videoUrl": ""
                    }
                  ]
                }
                """));
        assertEquals(2, validSite.get("customerStories").size());
        assertEquals("/api/public/media/12", validSite.get("customerStories").get(0).get("coverUrl").asString());
        assertEquals("/images/factory.jpg", validSite.get("customerStories").get(1).get("coverUrl").asString());
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.SITE, validSite));

        JsonNode badVideoUrl = mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "customerStories": [
                    {
                      "quote": "测试证言",
                      "videoUrl": "javascript:alert(1)"
                    }
                  ]
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badVideoUrl));

        JsonNode badCoverUrl = mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "customerStories": [
                    {
                      "quote": "测试证言",
                      "coverUrl": "javascript:alert(1)"
                    }
                  ]
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badCoverUrl));
    }

    @Test
    void supportsSiteServicePages() throws Exception {
        JsonNode validSite = validator.validate(SiteConfigKey.SITE, mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "servicePages": {
                    "supply-chain": {
                      "pageTitle": "打造数字供应链体系",
                      "seoDescription": "全链路数字供应链协同平台",
                      "hero": {
                        "title": "打造数字供应链体系",
                        "subtitle": "提升全链运作效率",
                        "ctaText": "立即体验",
                        "image": "/api/public/media/12",
                        "badges": [
                          { "icon": "smart", "label": "智能" }
                        ]
                      },
                      "cardGrid": {
                        "heading": "核心能力",
                        "items": [
                          { "icon": "omni-channel", "title": "全渠道协同", "description": "互联互通", "bullets": ["支持全网协同"] }
                        ]
                      },
                      "splits": [
                        {
                          "title": "全流程覆盖",
                          "lines": ["打破信息壁垒"],
                          "image": "/images/dashboard.jpg",
                          "bg": "gray",
                          "imageSide": "right"
                        }
                      ]
                    }
                  }
                }
                """));
        JsonNode sc = validSite.get("servicePages").get("supply-chain");
        assertEquals("打造数字供应链体系", sc.get("pageTitle").asString());
        assertEquals("/api/public/media/12", sc.get("hero").get("image").asString());
        assertEquals("/images/dashboard.jpg", sc.get("splits").get(0).get("image").asString());
        assertDoesNotThrow(() -> validator.validateForPublish(SiteConfigKey.SITE, validSite));

        JsonNode badHeroImg = mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "servicePages": {
                    "supply-chain": {
                      "hero": { "image": "javascript:alert(1)" }
                    }
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badHeroImg));

        JsonNode badSplitImg = mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "servicePages": {
                    "supply-chain": {
                      "splits": [{ "title": "模块1", "image": "javascript:alert(1)" }]
                    }
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badSplitImg));
    }

    @Test
    void jsonRefsCollectsMediaIdsUrlsBodyHtmlAndConfigContentRefs() throws Exception {
        JsonNode config = mapper.readTree("""
                {
                  "logoMediaId": 1,
                  "qrCodes": [{ "label": "微信", "mediaId": 2 }],
                  "pageHeroes": {
                    "cases": { "bgImage": "/api/public/media/3", "bgVideo": "/api/admin/media/4/file" }
                  },
                  "bodyHtml": "<p><img data-media-id=\\"5\\" src=\\"/api/public/media/5\\"></p>",
                  "services": {
                    "groups": [{ "contentIds": [10, 11], "moreLink": { "type": "CONTENT", "contentType": "PRODUCT", "contentId": 12 } }]
                  },
                  "hero": {
                    "items": [{ "link": { "type": "CONSULT", "contentType": "SOLUTION", "contentId": 13 } }]
                  }
                }
                """);

        Set<Long> mediaIds = JsonRefs.mediaRefs(config).stream()
                .map(JsonRefs.MediaRef::mediaId)
                .collect(Collectors.toSet());
        assertEquals(Set.of(1L, 2L, 3L, 4L, 5L), mediaIds);

        Set<Long> contentIds = JsonRefs.configContentRefs(config).stream()
                .map(JsonRefs.ContentRef::contentId)
                .collect(Collectors.toSet());
        assertEquals(Set.of(10L, 11L, 12L, 13L), contentIds);
    }

    @Test
    void supportsSiteProductsPageAndAboutWorkplaceFields() throws Exception {
        JsonNode siteWithProducts = validator.validate(SiteConfigKey.SITE, mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "productsPage": {
                    "heroImage": "/images/dashboard.jpg",
                    "badges": [
                      { "key": "smart", "label": "智能" },
                      { "key": "collab", "label": "协同" }
                    ],
                    "valueCards": [
                      { "key": "omni-collab", "title": "全渠道协同", "description": "企业上下游与多源设备互联互通" }
                    ]
                  }
                }
                """));
        assertEquals("/images/dashboard.jpg", siteWithProducts.get("productsPage").get("heroImage").asString());
        assertEquals("智能", siteWithProducts.get("productsPage").get("badges").get(0).get("label").asString());
        assertEquals("全渠道协同", siteWithProducts.get("productsPage").get("valueCards").get(0).get("title").asString());

        JsonNode badProdImg = mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "productsPage": {
                    "heroImage": "javascript:alert(1)"
                  }
                }
                """);
        assertThrows(ApiException.class, () -> validator.validate(SiteConfigKey.SITE, badProdImg));

        JsonNode validAbout = validator.validate(SiteConfigKey.ABOUT, mapper.readTree("""
                {
                  "title": "关于我们",
                  "intro": "鑫链科技专注产业物联网。",
                  "tabLabels": ["公司概况", "新闻资讯", "招贤纳士"],
                  "welfareTitle": "薪酬与福利 极具竞争力",
                  "welfareSubtitle": "为你扫除后顾之忧。",
                  "recruitSloganTitle": "无限可能 等你探索",
                  "recruitSloganSubtitle": "共筑数字供应链未来",
                  "offices": [
                    {
                      "city": "珠海总部研发中心",
                      "phone": "400-886-9688",
                      "address": "广东省珠海市高新区",
                      "image": "/images/hm2-slide-3.jpg",
                      "mapX": 68,
                      "mapY": 81,
                      "landmark": "唐家湾科创海岸",
                      "riverLabel": "情侣北路海岸线",
                      "roads": ["港湾大道", "金唐东路", "科技六路"]
                    }
                  ]
                }
                """));
        assertEquals(3, validAbout.get("tabLabels").size());
        assertEquals("公司概况", validAbout.get("tabLabels").get(0).asString());
        assertEquals("无限可能 等你探索", validAbout.get("recruitSloganTitle").asString());
        assertEquals("唐家湾科创海岸", validAbout.get("offices").get(0).get("landmark").asString());
        assertEquals(3, validAbout.get("offices").get(0).get("roads").size());
    }

    @Test
    void supportsControlledVideoInHtmlAndSiteConfig() throws Exception {
        HtmlSanitizer sanitizer = new HtmlSanitizer();
        String safe = sanitizer.sanitize(
                "<p>介绍</p><video data-media-id=\"888\" src=\"https://evil.example/x.mp4\"></video>" +
                "<video src=\"https://evil.example/y.mp4\"></video>");
        assertTrue(safe.contains("data-media-id=\"888\""));
        assertTrue(safe.contains("src=\"/api/public/media/888\""));
        assertFalse(safe.contains("evil.example"));

        JsonNode siteWithVideo = validator.validate(SiteConfigKey.SITE, mapper.readTree("""
                {
                  "siteName": "鑫链科技",
                  "copyrightText": "© 2026 鑫链科技有限公司",
                  "productsPage": {
                    "heroImage": "/api/admin/media/888/file"
                  },
                  "servicePages": {
                    "supply-chain": {
                      "hero": { "image": "/api/public/media/888" },
                      "splits": [{ "title": "模块1", "image": "/api/public/media/888#video" }]
                    }
                  }
                }
                """));
        assertEquals("/api/public/media/888#video", siteWithVideo.get("productsPage").get("heroImage").asString());
        assertEquals("/api/public/media/888#video",
                siteWithVideo.get("servicePages").get("supply-chain").get("hero").get("image").asString());
        assertEquals("/api/public/media/888#video",
                siteWithVideo.get("servicePages").get("supply-chain").get("splits").get(0).get("image").asString());
    }
}

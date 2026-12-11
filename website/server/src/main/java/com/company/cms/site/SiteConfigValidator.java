package com.company.cms.site;

import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.FieldErrorItem;
import com.company.cms.common.HtmlSanitizer;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.JsonRefs;
import com.company.cms.media.MediaRow;
import com.company.cms.media.MediaService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 站点配置草稿校验与正向白名单归一化：
 * - 所有 URL / 路径 / 颜色字段强制协议与格式校验，消除存储型 XSS；
 * - 严格保留 ABOUT.bodyHtml / title / coverMediaId / seo (§6.11) 及 CONTACT 全部字段 (§6.12)；
 * - CONTACT.formEnabled 与 smsVerifyEnabled 默认 false (§6.12 & §7.2)；
 * - 发布时批量校验关联内容与死链阻断（含 HOME.consultation 与导航叶子 NONE 拦截）。
 */
@Component
public class SiteConfigValidator {

    private static final Pattern CONTROLLED_MEDIA_URL = Pattern.compile(
            "^/api/(?:public|admin)/media/(\\d{1,18})(?:/file)?(?:#video)?$");
    private static final Pattern HEX_COLOR = Pattern.compile(
            "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Pattern SERVICE_SLUG_PATTERN = Pattern.compile(
            "^[a-z0-9](?:[a-z0-9-]{0,48}[a-z0-9])?$");
    private static final int MAX_SERVICE_PAGES = 60;

    private final ObjectMapper objectMapper;
    private final HtmlSanitizer htmlSanitizer;
    private final LinkResolver links;
    private final MediaService mediaService;
    private final ContentRepository contents;

    public SiteConfigValidator(ObjectMapper objectMapper, HtmlSanitizer htmlSanitizer,
                               LinkResolver links, MediaService mediaService,
                               ContentRepository contents) {
        this.objectMapper = objectMapper;
        this.htmlSanitizer = htmlSanitizer;
        this.links = links;
        this.mediaService = mediaService;
        this.contents = contents;
    }

    public JsonNode validate(SiteConfigKey key, JsonNode draft) {
        if (draft == null || !draft.isObject()) {
            throw ApiException.validation("draft", "配置内容必须是 JSON 对象");
        }
        List<FieldErrorItem> errors = new ArrayList<>();
        ObjectNode normalized = switch (key) {
            case SITE -> site(draft, errors);
            case NAVIGATION -> navigation(draft, errors);
            case ABOUT -> about(draft, errors);
            case CONTACT -> contact(draft, errors);
            case PRIVACY -> privacy(draft, errors);
            case HOME -> home(draft, errors);
        };
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "请检查配置内容", errors);
        }
        return normalized;
    }

    // -------------------------------------------------- SITE

    private ObjectNode site(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("siteName", limit(text(draft, "siteName"), 60, "siteName", "站点名称", errors));
        node.put("slogan", limit(text(draft, "slogan"), 100, "slogan", "标语", errors));
        String copyright = limit(text(draft, "copyrightText"), 120, "copyrightText", "版权文案", errors);
        if (copyright.isEmpty()) {
            copyright = limit(text(draft, "copyright"), 120, "copyrightText", "版权文案", errors);
        }
        node.put("copyrightText", copyright);
        node.put("icpText", limit(text(draft, "icpText"), 80, "icpText", "备案号", errors));
        node.put("icpUrl", externalOrEmpty(draft, "icpUrl", "icpUrl", "备案链接", errors));
        node.put("policeText", limit(text(draft, "policeText"), 80, "policeText", "公安备案号", errors));
        node.put("policeUrl", externalOrEmpty(draft, "policeUrl", "policeUrl", "公安备案链接", errors));

        Long logoId = mediaId(draft.get("logoMediaId"), "logoMediaId", "Logo", errors);
        if (logoId != null) {
            node.put("logoMediaId", logoId);
        }
        node.put("logoAlt", limit(text(draft, "logoAlt"), 120, "logoAlt", "Logo 替代文字", errors));
        Long faviconId = mediaId(draft.get("faviconMediaId"), "faviconMediaId", "站点图标", errors);
        if (faviconId != null) {
            node.put("faviconMediaId", faviconId);
        }

        JsonNode seo = draft.get("defaultSeo");
        ObjectNode seoNode = objectMapper.createObjectNode();
        seoNode.put("title", limit(text(seo, "title"), 80, "defaultSeo.title", "默认标题", errors));
        seoNode.put("description", limit(text(seo, "description"), 200, "defaultSeo.description", "默认描述", errors));
        node.set("defaultSeo", seoNode);

        ArrayNode groups = objectMapper.createArrayNode();
        JsonNode footerGroups = draft.get("footerGroups");
        if (footerGroups != null && footerGroups.isArray()) {
            if (footerGroups.size() > 4) {
                errors.add(new FieldErrorItem("footerGroups", "页脚分组最多 4 组"));
            }
            for (int i = 0; i < Math.min(footerGroups.size(), 4); i++) {
                JsonNode group = footerGroups.get(i);
                String path = "footerGroups[" + i + "]";
                ObjectNode item = objectMapper.createObjectNode();
                String title = limit(text(group, "title"), 20, path + ".title", "分组标题", errors);
                if (title.isEmpty()) {
                    errors.add(new FieldErrorItem(path + ".title", "请填写分组标题"));
                }
                item.put("title", title);
                item.set("links", navLinks(group.get("links"), path + ".links", 10, errors));
                groups.add(item);
            }
        }
        node.set("footerGroups", groups);

        ArrayNode qrCodes = objectMapper.createArrayNode();
        JsonNode rawQrs = draft.get("qrCodes");
        if (rawQrs != null && rawQrs.isArray()) {
            if (rawQrs.size() > 4) {
                errors.add(new FieldErrorItem("qrCodes", "页脚二维码最多 4 个"));
            }
            for (int i = 0; i < Math.min(rawQrs.size(), 4); i++) {
                JsonNode q = rawQrs.get(i);
                if (q == null || !q.isObject()) continue;
                String path = "qrCodes[" + i + "]";
                ObjectNode qNode = objectMapper.createObjectNode();
                qNode.put("label", limit(text(q, "label"), 20, path + ".label", "二维码名称", errors));
                Long qMediaId = mediaId(q.get("mediaId"), path + ".mediaId", "二维码图片", errors);
                if (qMediaId != null) {
                    qNode.put("mediaId", qMediaId);
                    qNode.put("imageUrl", "/api/public/media/" + qMediaId);
                }
                qrCodes.add(qNode);
            }
        }
        node.set("qrCodes", qrCodes);

        ArrayNode contactEmails = objectMapper.createArrayNode();
        JsonNode rawEmails = draft.get("contactEmails");
        if (rawEmails != null && rawEmails.isArray()) {
            if (rawEmails.size() > 6) {
                errors.add(new FieldErrorItem("contactEmails", "联系邮箱最多 6 个"));
            }
            for (int i = 0; i < Math.min(rawEmails.size(), 6); i++) {
                JsonNode em = rawEmails.get(i);
                if (em == null || !em.isObject()) continue;
                String path = "contactEmails[" + i + "]";
                String emailAddr = limit(text(em, "email"), 120, path + ".email", "联系邮箱", errors);
                if (emailAddr.isEmpty()) continue;
                if (!emailAddr.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                    errors.add(new FieldErrorItem(path + ".email", "邮箱格式不正确"));
                }
                ObjectNode emNode = objectMapper.createObjectNode();
                emNode.put("email", emailAddr);
                emNode.put("desc", limit(text(em, "desc"), 40, path + ".desc", "邮箱用途说明", errors));
                contactEmails.add(emNode);
            }
        }
        node.set("contactEmails", contactEmails);

        JsonNode rawHeroes = draft.get("pageHeroes");
        if (rawHeroes != null && rawHeroes.isObject()) {
            ObjectNode heroesNode = objectMapper.createObjectNode();
            for (String pageKey : List.of("products", "solutions", "cases", "news")) {
                JsonNode ph = rawHeroes.get(pageKey);
                if (ph != null && ph.isObject()) {
                    String path = "pageHeroes." + pageKey;
                    ObjectNode phNode = objectMapper.createObjectNode();
                    phNode.put("title", limit(text(ph, "title"), 60, path + ".title", "栏目标题", errors));
                    phNode.put("subtitle", limit(text(ph, "subtitle"), 200, path + ".subtitle", "栏目副标题", errors));
                    phNode.put("eyebrow", limit(text(ph, "eyebrow"), 40, path + ".eyebrow", "栏目眉题", errors));
                    String bgType = text(ph, "bgType");
                    if (!Set.of("default", "image", "video").contains(bgType)) {
                        bgType = "default";
                    }
                    phNode.put("bgType", bgType);
                    phNode.put("bgImage", mediaOrExternalUrl(ph, "bgImage", path + ".bgImage", "背景图地址", errors));
                    phNode.put("bgVideo", mediaOrExternalUrl(ph, "bgVideo", path + ".bgVideo", "背景视频地址", errors));
                    double opacity = ph.get("overlayOpacity") != null && ph.get("overlayOpacity").isNumber()
                            ? Math.max(0.0, Math.min(1.0, ph.get("overlayOpacity").asDouble())) : 0.55;
                    phNode.put("overlayOpacity", opacity);
                    heroesNode.set(pageKey, phNode);
                }
            }
            node.set("pageHeroes", heroesNode);
        }

        ArrayNode customerStories = objectMapper.createArrayNode();
        JsonNode rawStories = draft.get("customerStories");
        if (rawStories != null && rawStories.isArray()) {
            if (rawStories.size() > 12) {
                errors.add(new FieldErrorItem("customerStories", "客户成功故事最多 12 条"));
            }
            for (int i = 0; i < Math.min(rawStories.size(), 12); i++) {
                JsonNode st = rawStories.get(i);
                if (st == null || !st.isObject()) continue;
                String path = "customerStories[" + i + "]";
                String quote = limit(text(st, "quote"), 400, path + ".quote", "客户证言", errors);
                if (quote.isEmpty()) continue;
                ObjectNode stNode = objectMapper.createObjectNode();
                stNode.put("quote", quote);
                stNode.put("author", limit(text(st, "author"), 60, path + ".author", "证言人", errors));
                stNode.put("company", limit(text(st, "company"), 60, path + ".company", "客户公司", errors));
                stNode.put("logoText", limit(text(st, "logoText"), 40, path + ".logoText", "标识文字", errors));
                Long coverId = mediaId(st.get("coverMediaId"), path + ".coverMediaId", "故事封面图", errors);
                if (coverId != null) {
                    stNode.put("coverMediaId", coverId);
                    stNode.put("coverUrl", "/api/public/media/" + coverId);
                } else {
                    stNode.put("coverUrl", mediaOrLocalImageUrl(st, "coverUrl", path + ".coverUrl", "故事封面图", errors));
                }
                stNode.put("videoUrl", mediaOrExternalUrl(st, "videoUrl", path + ".videoUrl", "视频链接", errors));
                String caseId = limit(text(st, "caseId"), 32, path + ".caseId", "关联案例ID", errors);
                if (!caseId.isEmpty()) {
                    if (!caseId.matches("^[a-zA-Z0-9_-]{1,32}$")) {
                        errors.add(new FieldErrorItem(path + ".caseId", "关联案例ID格式不正确"));
                    } else {
                        stNode.put("caseId", caseId);
                    }
                }
                customerStories.add(stNode);
            }
        }
        node.set("customerStories", customerStories);

        JsonNode rawServicePages = draft.get("servicePages");
        if (rawServicePages != null && rawServicePages.isObject()) {
            ObjectNode servicePagesNode = normalizeServicePages(rawServicePages, errors);
            if (!servicePagesNode.isEmpty()) {
                node.set("servicePages", servicePagesNode);
            }
        }

        JsonNode rawProdPage = draft.get("productsPage");
        if (rawProdPage != null && rawProdPage.isObject()) {
            ObjectNode prodPageNode = objectMapper.createObjectNode();
            prodPageNode.put("heroImage", mediaOrLocalImageUrl(
                    rawProdPage, "heroImage", "productsPage.heroImage", "首屏配图", errors));
            ArrayNode badgesNode = objectMapper.createArrayNode();
            JsonNode rawBadges = rawProdPage.get("badges");
            if (rawBadges != null && rawBadges.isArray()) {
                for (int i = 0; i < Math.min(rawBadges.size(), 6); i++) {
                    JsonNode b = rawBadges.get(i);
                    if (b == null || !b.isObject()) continue;
                    String bLabel = limit(text(b, "label"), 20, "productsPage.badges[" + i + "].label", "徽标文字", errors);
                    if (bLabel.isEmpty()) continue;
                    ObjectNode bNode = objectMapper.createObjectNode();
                    String bKey = limit(text(b, "key"), 30, "productsPage.badges[" + i + "].key", "徽标标识", errors);
                    bNode.put("key", bKey.isEmpty() ? "smart" : bKey);
                    bNode.put("label", bLabel);
                    badgesNode.add(bNode);
                }
            }
            prodPageNode.set("badges", badgesNode);

            ArrayNode cardsNode = objectMapper.createArrayNode();
            JsonNode rawCards = rawProdPage.get("valueCards");
            if (rawCards != null && rawCards.isArray()) {
                for (int i = 0; i < Math.min(rawCards.size(), 6); i++) {
                    JsonNode c = rawCards.get(i);
                    if (c == null || !c.isObject()) continue;
                    String cTitle = limit(text(c, "title"), 40, "productsPage.valueCards[" + i + "].title", "价值卡标题", errors);
                    if (cTitle.isEmpty()) continue;
                    ObjectNode cNode = objectMapper.createObjectNode();
                    String cKey = limit(text(c, "key"), 30, "productsPage.valueCards[" + i + "].key", "价值卡标识", errors);
                    cNode.put("key", cKey.isEmpty() ? "omni-collab" : cKey);
                    cNode.put("title", cTitle);
                    cNode.put("description", limit(text(c, "description"), 120,
                            "productsPage.valueCards[" + i + "].description", "价值卡描述", errors));
                    cardsNode.add(cNode);
                }
            }
            prodPageNode.set("valueCards", cardsNode);
            node.set("productsPage", prodPageNode);
        }

        return node;
    }

    private ObjectNode normalizeServicePages(JsonNode rawServicePages, List<FieldErrorItem> errors) {
        ObjectNode servicePagesNode = objectMapper.createObjectNode();
        int count = 0;
        for (Map.Entry<String, JsonNode> entry : rawServicePages.properties()) {
            String rawKey = entry.getKey();
            String slug = rawKey == null ? "" : rawKey.trim();
            JsonNode sp = entry.getValue();
            if (sp == null || !sp.isObject()) continue;
            if (!SERVICE_SLUG_PATTERN.matcher(slug).matches()) {
                errors.add(new FieldErrorItem("servicePages." + slug, "专题路径标识仅允许小写字母、数字与连字符"));
                continue;
            }
            count++;
            if (count > MAX_SERVICE_PAGES) {
                errors.add(new FieldErrorItem("servicePages", "数字供应链专题页最多 60 个"));
                break;
            }
            String basePath = "servicePages." + slug;
            ObjectNode spNode = objectMapper.createObjectNode();
            spNode.put("pageTitle", limit(text(sp, "pageTitle"), 60, basePath + ".pageTitle", "页面标题", errors));
            spNode.put("seoDescription", limit(text(sp, "seoDescription"), 300, basePath + ".seoDescription", "SEO描述", errors));

            JsonNode rawHero = sp.get("hero");
            if (rawHero != null && rawHero.isObject()) {
                ObjectNode heroNode = objectMapper.createObjectNode();
                String hPath = basePath + ".hero";
                heroNode.put("title", limit(text(rawHero, "title"), 80, hPath + ".title", "首屏标题", errors));
                heroNode.put("subtitle", limit(text(rawHero, "subtitle"), 200, hPath + ".subtitle", "首屏副标题", errors));
                heroNode.put("note", limit(text(rawHero, "note"), 120, hPath + ".note", "首屏注释", errors));
                heroNode.put("ctaText", limit(text(rawHero, "ctaText"), 30, hPath + ".ctaText", "按钮文案", errors));
                heroNode.put("image", mediaOrLocalImageUrl(rawHero, "image", hPath + ".image", "首屏配图", errors));
                heroNode.put("imageAlt", limit(text(rawHero, "imageAlt"), 120, hPath + ".imageAlt", "配图描述", errors));

                ArrayNode badgesNode = objectMapper.createArrayNode();
                JsonNode rawBadges = rawHero.get("badges");
                if (rawBadges != null && rawBadges.isArray()) {
                    for (int i = 0; i < Math.min(rawBadges.size(), 6); i++) {
                        JsonNode b = rawBadges.get(i);
                        if (b == null || !b.isObject()) continue;
                        String bLabel = limit(text(b, "label"), 30, hPath + ".badges[" + i + "].label", "徽标文字", errors);
                        if (bLabel.isEmpty()) continue;
                        ObjectNode bNode = objectMapper.createObjectNode();
                        bNode.put("icon", limit(text(b, "icon"), 30, hPath + ".badges[" + i + "].icon", "徽标图标", errors));
                        bNode.put("label", bLabel);
                        badgesNode.add(bNode);
                    }
                }
                heroNode.set("badges", badgesNode);
                spNode.set("hero", heroNode);
            }

            JsonNode rawGrid = sp.get("cardGrid");
            if (rawGrid != null && rawGrid.isObject()) {
                ObjectNode gridNode = objectMapper.createObjectNode();
                String gPath = basePath + ".cardGrid";
                gridNode.put("heading", limit(text(rawGrid, "heading"), 80, gPath + ".heading", "卡片区标题", errors));
                ArrayNode itemsNode = objectMapper.createArrayNode();
                JsonNode rawItems = rawGrid.get("items");
                if (rawItems != null && rawItems.isArray()) {
                    for (int i = 0; i < Math.min(rawItems.size(), 8); i++) {
                        JsonNode item = rawItems.get(i);
                        if (item == null || !item.isObject()) continue;
                        String iPath = gPath + ".items[" + i + "]";
                        String iTitle = limit(text(item, "title"), 60, iPath + ".title", "卡片标题", errors);
                        if (iTitle.isEmpty()) continue;
                        ObjectNode iNode = objectMapper.createObjectNode();
                        iNode.put("icon", limit(text(item, "icon"), 30, iPath + ".icon", "卡片图标", errors));
                        iNode.put("title", iTitle);
                        iNode.put("description", limit(text(item, "description"), 200, iPath + ".description", "卡片描述", errors));
                        iNode.set("bullets", stringList(item.get("bullets"), 6, 200, iPath + ".bullets", "要点列表", errors));
                        itemsNode.add(iNode);
                    }
                }
                gridNode.set("items", itemsNode);
                spNode.set("cardGrid", gridNode);
            }

            JsonNode rawBanner = sp.get("overviewBanner");
            if (rawBanner != null && rawBanner.isObject()) {
                ObjectNode bannerNode = objectMapper.createObjectNode();
                String bPath = basePath + ".overviewBanner";
                bannerNode.put("heading", limit(text(rawBanner, "heading"), 80, bPath + ".heading", "概览标题", errors));
                bannerNode.set("lines", stringList(rawBanner.get("lines"), 6, 300, bPath + ".lines", "概览说明", errors));
                bannerNode.put("image", mediaOrLocalImageUrl(rawBanner, "image", bPath + ".image", "概览配图", errors));
                bannerNode.put("imageAlt", limit(text(rawBanner, "imageAlt"), 120, bPath + ".imageAlt", "配图描述", errors));
                spNode.set("overviewBanner", bannerNode);
            }

            JsonNode rawSplits = sp.get("splits");
            if (rawSplits != null && rawSplits.isArray()) {
                ArrayNode splitsNode = objectMapper.createArrayNode();
                for (int i = 0; i < Math.min(rawSplits.size(), 12); i++) {
                    JsonNode split = rawSplits.get(i);
                    if (split == null || !split.isObject()) continue;
                    String sPath = basePath + ".splits[" + i + "]";
                    String sTitle = limit(text(split, "title"), 80, sPath + ".title", "模块标题", errors);
                    if (sTitle.isEmpty()) continue;
                    ObjectNode sNode = objectMapper.createObjectNode();
                    sNode.put("title", sTitle);
                    sNode.set("lines", stringList(split.get("lines"), 8, 400, sPath + ".lines", "模块文案", errors));
                    sNode.put("image", mediaOrLocalImageUrl(split, "image", sPath + ".image", "模块配图", errors));
                    sNode.put("imageAlt", limit(text(split, "imageAlt"), 120, sPath + ".imageAlt", "配图描述", errors));
                    String bg = text(split, "bg");
                    sNode.put("bg", "white".equals(bg) ? "white" : "gray");
                    String imageSide = text(split, "imageSide");
                    sNode.put("imageSide", "left".equals(imageSide) ? "left" : "right");
                    splitsNode.add(sNode);
                }
                spNode.set("splits", splitsNode);
            }

            JsonNode rawV5 = sp.get("valueGrid5");
            if (rawV5 != null && rawV5.isObject()) {
                ObjectNode v5Node = objectMapper.createObjectNode();
                String vPath = basePath + ".valueGrid5";
                v5Node.put("heading", limit(text(rawV5, "heading"), 80, vPath + ".heading", "价值区标题", errors));
                ArrayNode itemsNode = objectMapper.createArrayNode();
                JsonNode rawItems = rawV5.get("items");
                if (rawItems != null && rawItems.isArray()) {
                    for (int i = 0; i < Math.min(rawItems.size(), 8); i++) {
                        JsonNode item = rawItems.get(i);
                        if (item == null || !item.isObject()) continue;
                        String iPath = vPath + ".items[" + i + "]";
                        String iTitle = limit(text(item, "title"), 60, iPath + ".title", "价值标题", errors);
                        if (iTitle.isEmpty()) continue;
                        ObjectNode iNode = objectMapper.createObjectNode();
                        iNode.put("icon", limit(text(item, "icon"), 30, iPath + ".icon", "价值图标", errors));
                        iNode.put("title", iTitle);
                        iNode.set("lines", stringList(item.get("lines"), 6, 200, iPath + ".lines", "价值说明", errors));
                        itemsNode.add(iNode);
                    }
                }
                v5Node.set("items", itemsNode);
                spNode.set("valueGrid5", v5Node);
            }

            JsonNode rawAdv = sp.get("advantagesList");
            if (rawAdv != null && rawAdv.isObject()) {
                ObjectNode advNode = objectMapper.createObjectNode();
                String aPath = basePath + ".advantagesList";
                advNode.put("heading", limit(text(rawAdv, "heading"), 80, aPath + ".heading", "优势区标题", errors));
                ArrayNode itemsNode = objectMapper.createArrayNode();
                JsonNode rawItems = rawAdv.get("items");
                if (rawItems != null && rawItems.isArray()) {
                    for (int i = 0; i < Math.min(rawItems.size(), 8); i++) {
                        JsonNode item = rawItems.get(i);
                        if (item == null || !item.isObject()) continue;
                        String iPath = aPath + ".items[" + i + "]";
                        String iTitle = limit(text(item, "title"), 60, iPath + ".title", "优势标题", errors);
                        if (iTitle.isEmpty()) continue;
                        ObjectNode iNode = objectMapper.createObjectNode();
                        iNode.put("icon", limit(text(item, "icon"), 30, iPath + ".icon", "优势图标", errors));
                        iNode.put("title", iTitle);
                        iNode.put("description", limit(text(item, "description"), 300, iPath + ".description", "优势说明", errors));
                        itemsNode.add(iNode);
                    }
                }
                advNode.set("items", itemsNode);
                spNode.set("advantagesList", advNode);
            }

            servicePagesNode.set(slug, spNode);
        }
        return servicePagesNode;
    }

    // -------------------------------------------------- NAVIGATION

    private ObjectNode navigation(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        JsonNode items = draft.get("items");
        ArrayNode result = objectMapper.createArrayNode();
        if (items == null || !items.isArray() || items.isEmpty()) {
            errors.add(new FieldErrorItem("items", "请至少配置一项导航"));
        } else {
            if (items.size() > 8) {
                errors.add(new FieldErrorItem("items", "顶级导航最多 8 项"));
            }
            Set<String> labels = new HashSet<>();
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < Math.min(items.size(), 8); i++) {
                JsonNode item = items.get(i);
                String path = "items[" + i + "]";
                if (item == null || !item.isObject()) {
                    errors.add(new FieldErrorItem(path, "格式不正确"));
                    continue;
                }
                ObjectNode nav = objectMapper.createObjectNode();
                String key = stableKey(item, "nav", "key-" + i, keys, path, errors);
                nav.put("key", key);
                String label = limit(text(item, "label"), 20, path + ".label", "导航名称", errors);
                if (label.isEmpty()) {
                    errors.add(new FieldErrorItem(path + ".label", "请填写导航名称"));
                }
                if (!labels.add(label)) {
                    errors.add(new FieldErrorItem(path + ".label", "同级导航名称不能重复"));
                }
                nav.put("label", label);
                nav.put("enabled", bool(item, "enabled", true));
                nav.put("sortOrder", sortOrder(item, path, errors));
                nav.set("link", linkOrNull(item.get("link"), path + ".link", "导航链接", errors));

                JsonNode children = item.get("children");
                ArrayNode childNodes = objectMapper.createArrayNode();
                if (children != null && children.isArray() && !children.isEmpty()) {
                    if (children.size() > 10) {
                        errors.add(new FieldErrorItem(path + ".children", "子菜单最多 10 项"));
                    }
                    Set<String> childLabels = new HashSet<>();
                    Set<String> childKeys = new HashSet<>();
                    for (int j = 0; j < Math.min(children.size(), 10); j++) {
                        JsonNode child = children.get(j);
                        String childPath = path + ".children[" + j + "]";
                        if (child == null || !child.isObject()) {
                            errors.add(new FieldErrorItem(childPath, "格式不正确"));
                            continue;
                        }
                        ObjectNode childNode = objectMapper.createObjectNode();
                        childNode.put("key", stableKey(child, "nav", "key-c" + i + "-" + j,
                                childKeys, childPath, errors));
                        String childLabel = limit(text(child, "label"), 20,
                                childPath + ".label", "子菜单名称", errors);
                        if (childLabel.isEmpty()) {
                            errors.add(new FieldErrorItem(childPath + ".label", "请填写子菜单名称"));
                        }
                        if (!childLabels.add(childLabel)) {
                            errors.add(new FieldErrorItem(childPath + ".label", "同级导航名称不能重复"));
                        }
                        childNode.put("label", childLabel);
                        childNode.put("enabled", bool(child, "enabled", true));
                        childNode.put("sortOrder", sortOrder(child, childPath, errors));
                        childNode.set("link", linkOrNull(child.get("link"),
                                childPath + ".link", "子菜单链接", errors));
                        childNodes.add(childNode);
                    }
                }
                nav.set("children", childNodes);
                result.add(nav);
            }
        }
        node.set("items", result);

        ArrayNode megaResult = objectMapper.createArrayNode();
        JsonNode mega = draft.get("megaColumns");
        if (mega != null && mega.isArray()) {
            if (mega.size() > 8) {
                errors.add(new FieldErrorItem("megaColumns", "大菜单列最多 8 列"));
            }
            for (int i = 0; i < Math.min(mega.size(), 8); i++) {
                JsonNode col = mega.get(i);
                String path = "megaColumns[" + i + "]";
                if (col == null || !col.isObject()) continue;
                ObjectNode colNode = objectMapper.createObjectNode();
                colNode.put("title", limit(text(col, "title"), 30, path + ".title", "大菜单列标题", errors));
                colNode.put("url", internalOrExternalUrl(col, "url", path + ".url", "大菜单列跳转路径", errors));

                ArrayNode colItems = objectMapper.createArrayNode();
                JsonNode subItems = col.get("items");
                if (subItems != null && subItems.isArray()) {
                    for (int j = 0; j < Math.min(subItems.size(), 15); j++) {
                        JsonNode sub = subItems.get(j);
                        String subPath = path + ".items[" + j + "]";
                        if (sub == null || !sub.isObject()) continue;
                        ObjectNode subNode = objectMapper.createObjectNode();
                        String label = limit(text(sub, "label"), 40, subPath + ".label", "项目名称", errors);
                        if (label.isEmpty()) {
                            errors.add(new FieldErrorItem(subPath + ".label", "请填写项目名称"));
                        }
                        subNode.put("label", label);
                        subNode.put("path", internalOrExternalUrl(sub, "path", subPath + ".path", "链接路径", errors));
                        subNode.put("tag", limit(text(sub, "tag"), 10, subPath + ".tag", "角标文案", errors));
                        subNode.put("isVideo", bool(sub, "isVideo", false));
                        subNode.put("videoUrl", mediaOrExternalUrl(sub, "videoUrl", subPath + ".videoUrl", "视频链接", errors));
                        subNode.put("videoTitle", limit(text(sub, "videoTitle"), 100, subPath + ".videoTitle", "视频标题", errors));
                        colItems.add(subNode);
                    }
                }
                colNode.set("items", colItems);
                megaResult.add(colNode);
            }
        }
        node.set("megaColumns", megaResult);

        JsonNode cta = draft.get("megaCta");
        if (cta != null && cta.isObject()) {
            ObjectNode ctaNode = objectMapper.createObjectNode();
            ctaNode.put("text", limit(text(cta, "text"), 100, "megaCta.text", "底部提示语", errors));
            ctaNode.put("linkText", limit(text(cta, "linkText"), 50, "megaCta.linkText", "底部链接文字", errors));
            node.set("megaCta", ctaNode);
        }

        return node;
    }

    private ArrayNode navLinks(JsonNode source, String field, int max, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || !source.isArray()) {
            return result;
        }
        if (source.size() > max) {
            errors.add(new FieldErrorItem(field, "链接最多 " + max + " 项"));
        }
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < Math.min(source.size(), max); i++) {
            JsonNode item = source.get(i);
            String path = field + "[" + i + "]";
            if (item == null || !item.isObject()) {
                errors.add(new FieldErrorItem(path, "格式不正确"));
                continue;
            }
            ObjectNode node = objectMapper.createObjectNode();
            node.put("key", stableKey(item, "lnk", "key-l" + i, keys, path, errors));
            String label = limit(text(item, "label"), 20, path + ".label", "链接名称", errors);
            if (label.isEmpty()) {
                errors.add(new FieldErrorItem(path + ".label", "请填写链接名称"));
            }
            node.put("label", label);
            node.put("enabled", bool(item, "enabled", true));
            node.put("sortOrder", sortOrder(item, path, errors));
            node.set("link", linkOrNull(item.get("link"), path + ".link", "链接", errors));
            result.add(node);
        }
        return result;
    }

    // -------------------------------------------------- ABOUT

    private ObjectNode about(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        // 对齐 §6.11 核心字段：title / coverMediaId / intro / bodyHtml / seo
        node.put("title", limit(text(draft, "title"), 60, "title", "页面标题", errors));
        Long coverMediaId = mediaId(draft.get("coverMediaId"), "coverMediaId", "封面图", errors);
        if (coverMediaId != null) {
            node.put("coverMediaId", coverMediaId);
        }
        String rawBody = text(draft, "bodyHtml");
        if (rawBody.length() > HtmlSanitizer.MAX_LENGTH) {
            errors.add(new FieldErrorItem("bodyHtml", "正文不能超过 " + HtmlSanitizer.MAX_LENGTH + " 字符"));
        }
        String sanitizedBody = htmlSanitizer.sanitize(rawBody);
        if (sanitizedBody.length() > HtmlSanitizer.MAX_LENGTH) {
            errors.add(new FieldErrorItem("bodyHtml", "正文清洗后不能超过 " + HtmlSanitizer.MAX_LENGTH + " 字符"));
        }
        validateBodyHtmlMedia(sanitizedBody, "bodyHtml", errors);
        node.put("bodyHtml", sanitizedBody);

        JsonNode seo = draft.get("seo");
        if (seo != null && seo.isObject()) {
            ObjectNode seoNode = objectMapper.createObjectNode();
            seoNode.put("title", limit(text(seo, "title"), 80, "seo.title", "SEO 标题", errors));
            seoNode.put("description", limit(text(seo, "description"), 200, "seo.description", "SEO 描述", errors));
            node.set("seo", seoNode);
        }

        node.put("heroTitle", limit(text(draft, "heroTitle"), 100, "heroTitle", "首屏标题", errors));
        node.put("heroSubtitle", limit(text(draft, "heroSubtitle"), 500, "heroSubtitle", "首屏副标题", errors));
        node.put("heroEyebrow", limit(text(draft, "heroEyebrow"), 60, "heroEyebrow", "首屏眉标", errors));
        String heroBgType = text(draft, "heroBgType");
        node.put("heroBgType", Set.of("default", "image", "video").contains(heroBgType) ? heroBgType : "default");
        node.put("heroBgImage", mediaOrExternalUrl(draft, "heroBgImage", "heroBgImage", "首屏背景图", errors));
        node.put("heroBgVideo", mediaOrExternalUrl(draft, "heroBgVideo", "heroBgVideo", "首屏背景视频", errors));
        node.put("showHeroLogoMark", bool(draft, "showHeroLogoMark", false));

        node.put("showIntro", bool(draft, "showIntro", true));
        String introImage = mediaOrLocalImageUrl(draft, "introImage", "introImage", "简介图片", errors);
        boolean hasIntroImg = !introImage.isEmpty();
        node.put("showIntroImage", bool(draft, "showIntroImage", hasIntroImg));
        String defaultMode = hasIntroImg ? "image" : "none";
        node.put("introImageMode", text(draft, "introImageMode").isEmpty() ? defaultMode : text(draft, "introImageMode"));
        node.put("showCeoLetter", bool(draft, "showCeoLetter", true));
        node.put("showQualifications", bool(draft, "showQualifications", true));
        node.put("showMilestones", bool(draft, "showMilestones", true));
        node.put("showOffices", bool(draft, "showOffices", true));

        node.put("introTitle", limit(text(draft, "introTitle"), 60, "introTitle", "简介标题", errors));
        node.put("intro", limit(text(draft, "intro"), 2000, "intro", "公司简介", errors));
        node.put("introImage", introImage);
        node.put("milestonesImage", mediaOrLocalImageUrl(draft, "milestonesImage", "milestonesImage", "发展历程图片", errors));
        node.put("mission", limit(text(draft, "mission"), 2000, "mission", "使命", errors));
        node.put("vision", limit(text(draft, "vision"), 500, "vision", "愿景", errors));
        node.put("teamTitle", limit(text(draft, "teamTitle"), 60, "teamTitle", "团队标题", errors));
        node.put("resourcesTitle", limit(text(draft, "resourcesTitle"), 60, "resourcesTitle", "资料库标题", errors));
        node.put("joinTitle", limit(text(draft, "joinTitle"), 60, "joinTitle", "招聘横幅标题", errors));
        node.put("joinButtonText", limit(text(draft, "joinButtonText"), 20, "joinButtonText", "招聘按钮文字", errors));
        node.put("joinUrl", internalOrExternalUrl(draft, "joinUrl", "joinUrl", "招聘链接", errors));

        JsonNode rawCeo = draft.get("ceoLetter");
        if (rawCeo != null && rawCeo.isObject()) {
            ObjectNode ceoNode = objectMapper.createObjectNode();
            ceoNode.put("leftQuote", limit(text(rawCeo, "leftQuote"), 300, "ceoLetter.leftQuote", "左侧引言", errors));
            ceoNode.put("title", limit(text(rawCeo, "title"), 100, "ceoLetter.title", "致辞标题", errors));
            ceoNode.put("signature", limit(text(rawCeo, "signature"), 50, "ceoLetter.signature", "署名", errors));
            ceoNode.put("buttonText", limit(text(rawCeo, "buttonText"), 20, "ceoLetter.buttonText", "按钮文字", errors));
            ceoNode.set("excerpt", stringList(rawCeo.get("excerpt"), 6, 500, "ceoLetter.excerpt", "摘要段落", errors));
            ceoNode.set("fullParagraphs", stringList(rawCeo.get("fullParagraphs"), 15, 1000, "ceoLetter.fullParagraphs", "全文段落", errors));
            node.set("ceoLetter", ceoNode);
        }

        ArrayNode teamList = objectMapper.createArrayNode();
        JsonNode rawTeam = draft.get("teamMembers");
        if (rawTeam != null && rawTeam.isArray()) {
            for (int i = 0; i < Math.min(rawTeam.size(), 20); i++) {
                JsonNode m = rawTeam.get(i);
                if (m == null || !m.isObject()) continue;
                String path = "teamMembers[" + i + "]";
                String name = limit(text(m, "name"), 40, path + ".name", "成员姓名", errors);
                if (name.isEmpty()) continue;
                ObjectNode mNode = objectMapper.createObjectNode();
                mNode.put("name", name);
                mNode.put("role", limit(text(m, "role"), 60, path + ".role", "职位", errors));
                mNode.put("avatar", mediaOrExternalUrl(m, "avatar", path + ".avatar", "头像地址", errors));
                mNode.set("bio", stringList(m.get("bio"), 10, 600, path + ".bio", "履历段落", errors));
                teamList.add(mNode);
            }
        }
        node.set("teamMembers", teamList);

        ArrayNode resList = objectMapper.createArrayNode();
        JsonNode rawRes = draft.get("resources");
        if (rawRes != null && rawRes.isArray()) {
            for (int i = 0; i < Math.min(rawRes.size(), 30); i++) {
                JsonNode r = rawRes.get(i);
                if (r == null || !r.isObject()) continue;
                String path = "resources[" + i + "]";
                String rTitle = limit(text(r, "title"), 80, path + ".title", "资料标题", errors);
                if (rTitle.isEmpty()) continue;
                ObjectNode rNode = objectMapper.createObjectNode();
                rNode.put("category", limit(text(r, "category"), 30, path + ".category", "资料分类", errors));
                rNode.put("title", rTitle);
                rNode.put("logoText", limit(text(r, "logoText"), 50, path + ".logoText", "封面文字", errors));
                rNode.put("logoColor", safeColor(r, "logoColor", path + ".logoColor", "封面底色", errors));
                rNode.put("url", internalOrExternalUrl(r, "url", path + ".url", "资料链接", errors));
                rNode.put("isVideo", bool(r, "isVideo", false));
                resList.add(rNode);
            }
        }
        node.set("resources", resList);

        ArrayNode storyList = objectMapper.createArrayNode();
        JsonNode rawStories = draft.get("customerStories");
        if (rawStories != null && rawStories.isArray()) {
            for (int i = 0; i < Math.min(rawStories.size(), 20); i++) {
                JsonNode st = rawStories.get(i);
                if (st == null || !st.isObject()) continue;
                String path = "customerStories[" + i + "]";
                String quote = limit(text(st, "quote"), 400, path + ".quote", "证言内容", errors);
                if (quote.isEmpty()) continue;
                ObjectNode stNode = objectMapper.createObjectNode();
                stNode.put("quote", quote);
                stNode.put("author", limit(text(st, "author"), 60, path + ".author", "证言人", errors));
                stNode.put("company", limit(text(st, "company"), 60, path + ".company", "客户公司", errors));
                stNode.put("logoText", limit(text(st, "logoText"), 40, path + ".logoText", "标识文字", errors));
                stNode.put("videoUrl", mediaOrExternalUrl(st, "videoUrl", path + ".videoUrl", "视频地址", errors));
                storyList.add(stNode);
            }
        }
        node.set("customerStories", storyList);

        ArrayNode valList = objectMapper.createArrayNode();
        JsonNode rawVals = draft.get("values");
        if (rawVals != null && rawVals.isArray()) {
            for (int i = 0; i < Math.min(rawVals.size(), 10); i++) {
                JsonNode v = rawVals.get(i);
                if (v == null || !v.isObject()) continue;
                String path = "values[" + i + "]";
                String vTitle = limit(text(v, "title"), 40, path + ".title", "价值观标题", errors);
                if (vTitle.isEmpty()) continue;
                ObjectNode vNode = objectMapper.createObjectNode();
                vNode.put("title", vTitle);
                vNode.set("lines", stringList(v.get("lines"), 6, 200, path + ".lines", "价值观诠释", errors));
                valList.add(vNode);
            }
        }
        node.set("values", valList);

        ArrayNode officeList = objectMapper.createArrayNode();
        JsonNode rawOffices = draft.get("offices");
        if (rawOffices != null && rawOffices.isArray()) {
            for (int i = 0; i < Math.min(rawOffices.size(), 20); i++) {
                JsonNode o = rawOffices.get(i);
                if (o == null || !o.isObject()) continue;
                String path = "offices[" + i + "]";
                String city = limit(text(o, "city"), 40, path + ".city", "城市名称", errors);
                if (city.isEmpty()) continue;
                ObjectNode oNode = objectMapper.createObjectNode();
                oNode.put("city", city);
                oNode.put("phone", limit(text(o, "phone"), 40, path + ".phone", "分部电话", errors));
                oNode.put("address", limit(text(o, "address"), 150, path + ".address", "分部地址", errors));
                oNode.put("image", mediaOrLocalImageUrl(o, "image", path + ".image", "分部配图", errors));
                oNode.put("workplaceImage", mediaOrLocalImageUrl(o, "workplaceImage", path + ".workplaceImage", "工作地点图片", errors));
                oNode.put("mapX", Math.max(0, Math.min(100, intValue(o, "mapX", 65))));
                oNode.put("mapY", Math.max(0, Math.min(100, intValue(o, "mapY", 50))));
                oNode.put("landmark", limit(text(o, "landmark"), 60, path + ".landmark", "区域地标说明", errors));
                oNode.put("riverLabel", limit(text(o, "riverLabel"), 40, path + ".riverLabel", "水系/生态标签", errors));
                oNode.set("roads", stringList(o.get("roads"), 3, 30, path + ".roads", "周边道路名称", errors));
                officeList.add(oNode);
            }
        }
        node.set("offices", officeList);
        node.set("tabLabels", stringList(draft.get("tabLabels"), 3, 20, "tabLabels", "页签名称", errors));
        node.put("welfareTitle", limit(text(draft, "welfareTitle"), 60, "welfareTitle", "福利区标题", errors));
        node.put("welfareSubtitle", limit(text(draft, "welfareSubtitle"), 160, "welfareSubtitle", "福利区副标题", errors));
        node.put("recruitSloganTitle", limit(text(draft, "recruitSloganTitle"), 60, "recruitSloganTitle", "招聘标语主标题", errors));
        node.put("recruitSloganSubtitle", limit(text(draft, "recruitSloganSubtitle"), 160, "recruitSloganSubtitle", "招聘标语副标题", errors));

        ArrayNode certList = objectMapper.createArrayNode();
        JsonNode certs = draft.get("certificates");
        if (certs != null && certs.isArray()) {
            if (certs.size() > 12) {
                errors.add(new FieldErrorItem("certificates", "资质证书墙最多 12 条"));
            }
            for (int i = 0; i < Math.min(certs.size(), 12); i++) {
                JsonNode c = certs.get(i);
                if (c == null || !c.isObject()) continue;
                String path = "certificates[" + i + "]";
                String cTitle = limit(text(c, "title"), 80, path + ".title", "证书标题", errors);
                if (cTitle.isEmpty()) continue;
                ObjectNode cNode = objectMapper.createObjectNode();
                cNode.put("category", limit(text(c, "category"), 30, path + ".category", "证书分类", errors));
                cNode.put("title", cTitle);
                cNode.put("code", limit(text(c, "code"), 60, path + ".code", "证书编号", errors));
                Long cMedia = mediaId(c.get("mediaId"), path + ".mediaId", "证书图片", errors);
                if (cMedia != null) {
                    cNode.put("mediaId", cMedia);
                    cNode.put("imageUrl", "/api/public/media/" + cMedia);
                }
                certList.add(cNode);
            }
        }
        node.set("certificates", certList);

        String hrEmail = limit(text(draft, "hrEmail"), 120, "hrEmail", "招聘邮箱", errors);
        if (!hrEmail.isEmpty() && !hrEmail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            errors.add(new FieldErrorItem("hrEmail", "招聘邮箱格式不正确"));
        }
        node.put("hrEmail", hrEmail);

        ArrayNode welfareList = objectMapper.createArrayNode();
        JsonNode welfares = draft.get("welfareItems");
        if (welfares != null && welfares.isArray()) {
            for (int i = 0; i < Math.min(welfares.size(), 12); i++) {
                JsonNode w = welfares.get(i);
                if (w == null || !w.isObject()) continue;
                String path = "welfareItems[" + i + "]";
                String wTitle = limit(text(w, "title"), 30, path + ".title", "福利名称", errors);
                if (wTitle.isEmpty()) continue;
                ObjectNode wNode = objectMapper.createObjectNode();
                String wKey = limit(text(w, "key"), 30, path + ".key", "福利图标键", errors);
                wNode.put("key", wKey.isEmpty() ? "w-" + i : wKey);
                wNode.put("title", wTitle);
                wNode.put("iconImage", mediaOrLocalImageUrl(w, "iconImage", path + ".iconImage", "福利自定义图标", errors));
                welfareList.add(wNode);
            }
        }
        node.set("welfareItems", welfareList);

        ArrayNode jobList = objectMapper.createArrayNode();
        JsonNode jobs = draft.get("jobOpenings");
        if (jobs != null && jobs.isArray()) {
            if (jobs.size() > 20) {
                errors.add(new FieldErrorItem("jobOpenings", "招聘职位最多 20 条"));
            }
            for (int i = 0; i < Math.min(jobs.size(), 20); i++) {
                JsonNode job = jobs.get(i);
                if (job == null || !job.isObject()) continue;
                String path = "jobOpenings[" + i + "]";
                String jTitle = limit(text(job, "title"), 60, path + ".title", "职位名称", errors);
                if (jTitle.isEmpty()) continue;
                ObjectNode jNode = objectMapper.createObjectNode();
                String jKey = limit(text(job, "key"), 30, path + ".key", "职位标识", errors);
                jNode.put("key", jKey.isEmpty() ? "job-" + i : jKey);
                jNode.put("title", jTitle);
                jNode.put("icon", limit(text(job, "icon"), 30, path + ".icon", "职位图标", errors));
                jNode.put("iconImage", mediaOrLocalImageUrl(job, "iconImage", path + ".iconImage", "职位自定义图片", errors));
                jNode.put("location", limit(text(job, "location"), 60, path + ".location", "工作地点", errors));
                jNode.set("duties", stringList(job.get("duties"), 12, 300, path + ".duties", "岗位职责", errors));
                jNode.set("requirements", stringList(job.get("requirements"), 12, 300, path + ".requirements", "职位要求", errors));
                jobList.add(jNode);
            }
        }
        node.set("jobOpenings", jobList);

        ArrayNode milestones = objectMapper.createArrayNode();
        JsonNode source = draft.get("milestones");
        if (source != null && source.isArray()) {
            if (source.size() > 20) {
                errors.add(new FieldErrorItem("milestones", "发展历程最多 20 条"));
            }
            for (int i = 0; i < Math.min(source.size(), 20); i++) {
                JsonNode item = source.get(i);
                String path = "milestones[" + i + "]";
                String year = text(item, "year");
                if (!year.matches("^\\d{4}$")) {
                    errors.add(new FieldErrorItem(path + ".year", "年份需为 4 位数字"));
                }
                ObjectNode milestone = objectMapper.createObjectNode();
                milestone.put("year", year);
                milestone.put("title", limit(text(item, "title"), 50, path + ".title", "标题", errors));
                milestone.put("description",
                        limit(text(item, "description"), 300, path + ".description", "说明", errors));
                milestone.put("sortOrder", sortOrder(item, path, errors));
                milestones.add(milestone);
            }
        }
        node.set("milestones", milestones);

        ArrayNode qualifications = objectMapper.createArrayNode();
        JsonNode quals = draft.get("qualifications");
        if (quals != null && quals.isArray()) {
            if (quals.size() > 12) {
                errors.add(new FieldErrorItem("qualifications", "企业资质最多 12 条"));
            }
            for (int i = 0; i < Math.min(quals.size(), 12); i++) {
                JsonNode item = quals.get(i);
                String path = "qualifications[" + i + "]";
                ObjectNode qual = objectMapper.createObjectNode();
                qual.put("name", limit(text(item, "name"), 60, path + ".name", "名称", errors));
                qual.put("description",
                        limit(text(item, "description"), 300, path + ".description", "说明", errors));
                Long qMedia = mediaId(item.get("mediaId"), path + ".mediaId", "资质图片", errors);
                if (qMedia != null) {
                    qual.put("mediaId", qMedia);
                    qual.put("imageUrl", "/api/public/media/" + qMedia);
                }
                qualifications.add(qual);
            }
        }
        node.set("qualifications", qualifications);
        return node;
    }

    // -------------------------------------------------- CONTACT

    private ObjectNode contact(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        String title = limit(text(draft, "title"), 50, "title", "页面标题", errors);
        node.put("title", title.isEmpty() ? "联系我们" : title);
        node.put("companyName", limit(text(draft, "companyName"), 100, "companyName", "公司全称", errors));
        node.put("description", limit(text(draft, "description"), 300, "description", "页面描述", errors));
        String formTitle = limit(text(draft, "formTitle"), 40, "formTitle", "弹窗表单标题", errors);
        node.put("formTitle", formTitle.isEmpty() ? "预约产品展示" : formTitle);
        node.put("successText", limit(text(draft, "successText"), 100, "successText", "提交成功提示", errors));
        // 对齐 §6.12 与 §7.2：formEnabled 与 smsVerifyEnabled 默认均为 false
        node.put("formEnabled", bool(draft, "formEnabled", false));
        node.put("smsVerifyEnabled", bool(draft, "smsVerifyEnabled", false));
        node.put("phone", limit(text(draft, "phone"), 32, "phone", "联系电话", errors));
        String email = limit(text(draft, "email"), 120, "email", "邮箱", errors);
        if (!email.isEmpty() && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            errors.add(new FieldErrorItem("email", "邮箱格式不正确"));
        }
        node.put("email", email);
        node.put("address", limit(text(draft, "address"), 200, "address", "地址", errors));
        String hours = text(draft, "serviceHours");
        if (hours.isEmpty()) {
            hours = text(draft, "hours");
        }
        hours = limit(hours, 100, "hours", "服务时间", errors);
        node.put("hours", hours);
        node.put("serviceHours", hours);
        node.put("mapUrl", externalOrEmpty(draft, "mapUrl", "mapUrl", "地图链接", errors));
        Long qrMediaId = mediaId(draft.get("qrMediaId"), "qrMediaId", "联系二维码", errors);
        if (qrMediaId != null) {
            node.put("qrMediaId", qrMediaId);
            node.put("qrImageUrl", "/api/public/media/" + qrMediaId);
        }
        node.put("qrLabel", limit(text(draft, "qrLabel"), 20, "qrLabel", "二维码说明", errors));
        return node;
    }

    // -------------------------------------------------- PRIVACY

    private ObjectNode privacy(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        String title = limit(text(draft, "title"), 60, "title", "隐私说明标题", errors);
        node.put("title", title.isEmpty() ? "隐私说明" : title);
        String updatedAt = text(draft, "updatedAt");
        try {
            node.put("updatedAt", LocalDate.parse(updatedAt).toString());
        } catch (DateTimeParseException ex) {
            errors.add(new FieldErrorItem("updatedAt", "更新日期格式需为 yyyy-MM-dd"));
            node.put("updatedAt", LocalDate.now(BUSINESS_ZONE).toString());
        }
        String rawBody = text(draft, "bodyHtml");
        if (rawBody.length() > HtmlSanitizer.MAX_LENGTH) {
            errors.add(new FieldErrorItem("bodyHtml", "隐私说明正文不能超过 " + HtmlSanitizer.MAX_LENGTH + " 字符"));
        }
        String body = htmlSanitizer.sanitize(rawBody);
        if (body.length() > HtmlSanitizer.MAX_LENGTH) {
            errors.add(new FieldErrorItem("bodyHtml", "隐私说明正文清洗后不能超过 " + HtmlSanitizer.MAX_LENGTH + " 字符"));
        }
        if (body.isBlank()) {
            errors.add(new FieldErrorItem("bodyHtml", "隐私说明正文不能为空"));
        }
        validateBodyHtmlMedia(body, "bodyHtml", errors);
        node.put("bodyHtml", body);
        return node;
    }

    // -------------------------------------------------- HOME

    private static final List<String> DEFAULT_HOME_SECTIONS = List.of(
            "metrics", "services", "cases", "customers", "news", "consultation");

    private ObjectNode home(JsonNode draft, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        node.set("sectionOrder", sectionOrder(draft.get("sectionOrder")));
        node.set("hero", hero(draft.get("hero"), errors));
        if (draft.get("metrics") != null && draft.get("metrics").isObject()) {
            node.set("metrics", metrics(draft.get("metrics"), errors));
        }
        node.set("services", services(draft.get("services"), errors));
        if (draft.get("features") != null && draft.get("features").isObject()) {
            node.set("features", features(draft.get("features"), errors));
        }
        node.set("cases", caseBlock(draft.get("cases"), errors));
        node.set("customers", customers(draft.get("customers"), errors));
        node.set("news", news(draft.get("news"), errors));
        if (draft.get("consultation") != null && draft.get("consultation").isObject()) {
            node.set("consultation", consultation(draft.get("consultation"), errors));
        }
        return node;
    }

    private ArrayNode sectionOrder(JsonNode source) {
        ArrayNode arr = objectMapper.createArrayNode();
        Set<String> added = new HashSet<>();
        if (source != null && source.isArray()) {
            for (JsonNode item : source) {
                String key = item != null && item.isString() ? item.asString().trim() : "";
                if (DEFAULT_HOME_SECTIONS.contains(key) && added.add(key)) {
                    arr.add(key);
                }
            }
        }
        for (String defKey : DEFAULT_HOME_SECTIONS) {
            if (added.add(defKey)) {
                arr.add(defKey);
            }
        }
        return arr;
    }

    private ObjectNode hero(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        ArrayNode items = objectMapper.createArrayNode();
        JsonNode list = source == null ? null : source.get("items");
        if (list != null && list.isArray()) {
            if (list.size() > 5) {
                errors.add(new FieldErrorItem("hero.items", "首屏最多 5 条"));
            }
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < Math.min(list.size(), 5); i++) {
                JsonNode item = list.get(i);
                String path = "hero.items[" + i + "]";
                if (item == null || !item.isObject()) {
                    errors.add(new FieldErrorItem(path, "格式不正确"));
                    continue;
                }
                ObjectNode heroItem = objectMapper.createObjectNode();
                heroItem.put("key", stableKey(item, "hero", "key-h" + i, keys, path, errors));
                heroItem.put("enabled", bool(item, "enabled", true));
                heroItem.put("sortOrder", sortOrder(item, path, errors));
                heroItem.put("title", limit(text(item, "title"), 40, path + ".title", "首屏标题", errors));
                heroItem.put("subtitle",
                        limit(text(item, "subtitle"), 100, path + ".subtitle", "首屏副标题", errors));
                heroItem.put("theme", "light".equals(text(item, "theme")) ? "light" : "dark");
                heroItem.put("titleColor", safeColor(item, "titleColor", path + ".titleColor", "标题颜色", errors));
                heroItem.put("subtitleColor", safeColor(item, "subtitleColor", path + ".subtitleColor", "副标题颜色", errors));
                heroItem.put("kickerColor", safeColor(item, "kickerColor", path + ".kickerColor", "眉题颜色", errors));
                heroItem.put("buttonBgColor", safeColor(item, "buttonBgColor", path + ".buttonBgColor", "按钮背景色", errors));
                heroItem.put("buttonTextColor", safeColor(item, "buttonTextColor", path + ".buttonTextColor", "按钮文字色", errors));
                heroItem.put("kicker", limit(text(item, "kicker"), 60, path + ".kicker", "眉题文案", errors));
                heroItem.put("badgeText", limit(text(item, "badgeText"), 20, path + ".badgeText", "提示文案", errors));
                Long desktop = mediaId(item.get("desktopMediaId"), path + ".desktopMediaId", "桌面图片", errors);
                if (desktop != null) {
                    heroItem.put("desktopMediaId", desktop);
                }
                Long mobile = mediaId(item.get("mobileMediaId"), path + ".mobileMediaId", "手机图片", errors);
                if (mobile != null) {
                    heroItem.put("mobileMediaId", mobile);
                }
                heroItem.put("imageAlt", limit(text(item, "imageAlt"), 120, path + ".imageAlt", "图片替代文字", errors));
                String buttonText = limit(text(item, "buttonText"), 12, path + ".buttonText", "按钮文案", errors);
                ObjectNode link = linkOrNull(item.get("link"), path + ".link", "按钮链接", errors);
                heroItem.put("buttonText", buttonText);
                heroItem.set("link", link);
                items.add(heroItem);
            }
        }
        node.set("items", items);
        return node;
    }

    private ObjectNode metrics(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = block(source, "metrics", "企业指标", errors);
        ArrayNode items = objectMapper.createArrayNode();
        JsonNode list = source == null ? null : source.get("items");
        if (list != null && list.isArray()) {
            if (list.size() > 8) {
                errors.add(new FieldErrorItem("metrics.items", "指标最多 8 条"));
            }
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < Math.min(list.size(), 8); i++) {
                JsonNode item = list.get(i);
                String path = "metrics.items[" + i + "]";
                if (item == null || !item.isObject()) {
                    errors.add(new FieldErrorItem(path, "格式不正确"));
                    continue;
                }
                ObjectNode metric = objectMapper.createObjectNode();
                metric.put("key", stableKey(item, "metric", "key-m" + i, keys, path, errors));
                metric.put("sortOrder", sortOrder(item, path, errors));
                metric.put("displayValue",
                        limit(text(item, "displayValue"), 16, path + ".displayValue", "展示值", errors));
                metric.put("unit", limit(text(item, "unit"), 8, path + ".unit", "单位", errors));
                metric.put("label", limit(text(item, "label"), 20, path + ".label", "指标名称", errors));
                metric.put("description",
                        limit(text(item, "description"), 80, path + ".description", "指标说明", errors));
                items.add(metric);
            }
        }
        node.set("items", items);
        return node;
    }

    private ObjectNode services(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = block(source, "services", "产品服务", errors);
        ArrayNode groups = objectMapper.createArrayNode();
        JsonNode list = source == null ? null : source.get("groups");
        if (list != null && list.isArray()) {
            if (list.size() > 4) {
                errors.add(new FieldErrorItem("services.groups", "核心产品卡片最多 4 组"));
            }
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < Math.min(list.size(), 4); i++) {
                JsonNode group = list.get(i);
                String path = "services.groups[" + i + "]";
                if (group == null || !group.isObject()) continue;
                ObjectNode item = objectMapper.createObjectNode();
                item.put("key", stableKey(group, "group", "key-g" + i, keys, path, errors));
                item.put("sortOrder", sortOrder(group, path, errors));
                item.put("title", limit(text(group, "title"), 30, path + ".title", "分组标题", errors));
                item.put("description",
                        limit(text(group, "description"), 200, path + ".description", "分组说明", errors));
                item.put("tag", limit(text(group, "tag"), 40, path + ".tag", "分组标签", errors));
                ArrayNode highlights = objectMapper.createArrayNode();
                JsonNode hNode = group.get("highlights");
                if (hNode != null && hNode.isArray()) {
                    for (int j = 0; j < Math.min(hNode.size(), 6); j++) {
                        JsonNode hItem = hNode.get(j);
                        String rawH = hItem != null && hItem.isString() ? hItem.asString().trim() : "";
                        String hText = limit(rawH, 40, path + ".highlights[" + j + "]", "亮点标签", errors);
                        if (!hText.isBlank()) {
                            highlights.add(hText);
                        }
                    }
                }
                item.set("highlights", highlights);
                String layout = text(group, "layout");
                item.put("layout", Set.of("auto", "left", "right").contains(layout) ? layout : "auto");
                Long image = mediaId(group.get("imageMediaId"), path + ".imageMediaId", "分组配图", errors);
                if (image != null) {
                    item.put("imageMediaId", image);
                }
                String contentType = text(group, "contentType");
                if (!Set.of("PRODUCT", "SOLUTION").contains(contentType)) {
                    contentType = "PRODUCT";
                }
                item.put("contentType", contentType);
                ArrayNode ids = idArray(group.get("contentIds"), path + ".contentIds", 6, errors);
                item.set("contentIds", ids);
                item.set("moreLink", linkOrNull(group.get("moreLink"), path + ".moreLink", "更多链接", errors));
                groups.add(item);
            }
        }
        node.set("groups", groups);
        return node;
    }

    private ObjectNode features(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("enabled", bool(source, "enabled", true));
        ArrayNode items = objectMapper.createArrayNode();
        JsonNode list = source == null ? null : source.get("items");
        if (list != null && list.isArray()) {
            if (list.size() > 6) {
                errors.add(new FieldErrorItem("features.items", "核心服务轮播最多 6 条"));
            }
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < Math.min(list.size(), 6); i++) {
                JsonNode item = list.get(i);
                String path = "features.items[" + i + "]";
                if (item == null || !item.isObject()) {
                    errors.add(new FieldErrorItem(path, "格式不正确"));
                    continue;
                }
                ObjectNode fItem = objectMapper.createObjectNode();
                fItem.put("key", stableKey(item, "feature", "key-f" + i, keys, path, errors));
                fItem.put("sortOrder", sortOrder(item, path, errors));
                fItem.put("title", limit(text(item, "title"), 40, path + ".title", "服务标题", errors));
                fItem.put("description", limit(text(item, "description"), 300, path + ".description", "服务介绍", errors));
                fItem.put("buttonText", limit(text(item, "buttonText"), 16, path + ".buttonText", "按钮文案", errors));
                Long image = mediaId(item.get("imageMediaId"), path + ".imageMediaId", "展示配图", errors);
                if (image != null) {
                    fItem.put("imageMediaId", image);
                }
                fItem.put("imageUrl", internalOrExternalUrl(item, "imageUrl", path + ".imageUrl", "默认配图路径", errors));
                fItem.set("link", linkOrNull(item.get("link"), path + ".link", "跳转动作", errors));
                items.add(fItem);
            }
        }
        node.set("items", items);
        return node;
    }

    private ObjectNode caseBlock(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = block(source, "cases", "客户案例", errors);
        node.set("contentIds", idArray(source == null ? null : source.get("contentIds"),
                "cases.contentIds", 6, errors));
        return node;
    }

    private ObjectNode customers(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = block(source, "customers", "客户标识", errors);
        node.put("marqueeEnabled", bool(source, "marqueeEnabled", false));
        node.put("marqueeSpeed", Math.max(1, Math.min(10, intValue(source, "marqueeSpeed", 5))));
        node.set("contentIds", idArray(source == null ? null : source.get("contentIds"),
                "customers.contentIds", 30, errors));
        return node;
    }

    private ObjectNode news(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = block(source, "news", "新闻动态", errors);
        String mode = text(source, "mode").toUpperCase(Locale.ROOT);
        if ("MANUAL".equals(mode)) {
            mode = "SELECTED";
        }
        // 对齐 §6.4F：默认 SELECTED
        if (!Set.of("SELECTED", "LATEST").contains(mode)) {
            mode = "SELECTED";
        }
        node.put("mode", mode);
        int limit = intValue(source, "limit", 3);
        limit = Math.max(1, Math.min(6, limit));
        node.put("limit", limit);
        node.set("contentIds", idArray(source == null ? null : source.get("contentIds"),
                "news.contentIds", 6, errors));
        return node;
    }

    private ObjectNode consultation(JsonNode source, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("enabled", bool(source, "enabled", true));
        node.put("title", limit(text(source, "title"), 40, "consultation.title", "咨询区标题", errors));
        node.put("subtitle",
                limit(text(source, "subtitle"), 200, "consultation.subtitle", "咨询区副标题", errors));
        node.put("buttonText",
                limit(text(source, "buttonText"), 12, "consultation.buttonText", "按钮文案", errors));
        ObjectNode link = linkOrNull(source == null ? null : source.get("link"),
                "consultation.link", "咨询动作", errors);
        // 对齐 §6.4G：仅允许 CONSULT 或指向 CONTACT 的 PAGE
        if (link != null && !isAllowedConsultationLink(link)) {
            errors.add(new FieldErrorItem("consultation.link", "咨询区仅允许「打开咨询表单」或「跳转联系我们页」"));
        }
        node.set("link", link);
        return node;
    }

    private boolean isAllowedConsultationLink(JsonNode link) {
        String type = text(link, "type").toUpperCase(Locale.ROOT);
        if ("CONSULT".equals(type)) {
            return true;
        }
        return "PAGE".equals(type) && "CONTACT".equalsIgnoreCase(text(link, "pageCode"));
    }

    private ObjectNode block(JsonNode source, String field, String label, List<FieldErrorItem> errors) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("enabled", bool(source, "enabled", true));
        node.put("title", limit(text(source, "title"), 40, field + ".title", label + "标题", errors));
        node.put("subtitle", limit(text(source, "subtitle"), 200, field + ".subtitle", label + "副标题", errors));
        return node;
    }

    private ArrayNode stringList(JsonNode source, int maxItems, int maxLen, String path, String label,
                                 List<FieldErrorItem> errors) {
        ArrayNode arr = objectMapper.createArrayNode();
        if (source == null || !source.isArray()) return arr;
        for (int i = 0; i < Math.min(source.size(), maxItems); i++) {
            JsonNode it = source.get(i);
            String val = it != null ? it.asString().trim() : "";
            if (!val.isEmpty()) {
                arr.add(limit(val, maxLen, path + "[" + i + "]", label, errors));
            }
        }
        return arr;
    }

    // -------------------------------------------------- 发布校验

    public void validateForPublish(SiteConfigKey key, JsonNode draft) {
        List<FieldErrorItem> errors = new ArrayList<>();
        switch (key) {
            case HOME -> publishHome(draft, errors);
            case NAVIGATION -> publishNavigation(draft, errors);
            case SITE -> publishSite(draft, errors);
            case CONTACT -> publishContact(draft, errors);
            case ABOUT -> publishAbout(draft, errors);
            case PRIVACY -> {
                if (text(draft, "bodyHtml").isBlank()) {
                    errors.add(new FieldErrorItem("bodyHtml", "隐私说明正文不能为空"));
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "发布前请先补全以下内容", errors);
        }
    }

    private void publishAbout(JsonNode draft, List<FieldErrorItem> errors) {
        if (text(draft, "title").isBlank() && text(draft, "heroTitle").isBlank()) {
            errors.add(new FieldErrorItem("title", "请填写关于我们页面标题"));
        }
        if (text(draft, "bodyHtml").isBlank() && text(draft, "intro").isBlank()) {
            errors.add(new FieldErrorItem("bodyHtml", "请填写公司简介或关于我们正文"));
        }
    }

    private void publishSite(JsonNode draft, List<FieldErrorItem> errors) {
        if (text(draft, "siteName").isBlank()) {
            errors.add(new FieldErrorItem("siteName", "站点名称不能为空"));
        }
        if (text(draft, "copyrightText").isBlank()) {
            errors.add(new FieldErrorItem("copyrightText", "版权文案不能为空"));
        }
        JsonNode footerGroups = draft.get("footerGroups");
        if (footerGroups != null && footerGroups.isArray()) {
            for (int i = 0; i < footerGroups.size(); i++) {
                JsonNode grpLinks = footerGroups.get(i).get("links");
                if (grpLinks != null && grpLinks.isArray()) {
                    for (int j = 0; j < grpLinks.size(); j++) {
                        JsonNode lnk = grpLinks.get(j);
                        if (bool(lnk, "enabled", true) && !links.publishable(lnk.get("link"), null)) {
                            errors.add(new FieldErrorItem("footerGroups[" + i + "].links[" + j + "].link",
                                    "页脚链接指向的目标内容不存在、尚未发布或类型不匹配"));
                        }
                    }
                }
            }
        }
    }

    private void publishContact(JsonNode draft, List<FieldErrorItem> errors) {
        if (text(draft, "phone").isBlank() && text(draft, "email").isBlank()) {
            errors.add(new FieldErrorItem("phone", "联系电话与邮箱至少填写一项"));
        }
        if (bool(draft, "formEnabled", false)) {
            if (text(draft, "formTitle").isBlank()) {
                errors.add(new FieldErrorItem("formTitle", "开启咨询表单时必须填写表单标题"));
            }
            if (text(draft, "successText").isBlank()) {
                errors.add(new FieldErrorItem("successText", "开启咨询表单时必须填写提交成功提示"));
            }
        }
    }

    private void publishNavigation(JsonNode draft, List<FieldErrorItem> errors) {
        JsonNode items = draft.get("items");
        if (items == null || !items.isArray() || items.isEmpty()) {
            errors.add(new FieldErrorItem("items", "请至少配置一项导航"));
            return;
        }
        boolean hasMega = draft.get("megaColumns") != null
                && draft.get("megaColumns").isArray()
                && !draft.get("megaColumns").isEmpty();
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            if (!bool(item, "enabled", true)) continue;

            JsonNode children = item.get("children");
            int enabledChildren = 0;
            if (children != null && children.isArray()) {
                for (int j = 0; j < children.size(); j++) {
                    JsonNode child = children.get(j);
                    if (!bool(child, "enabled", true)) continue;
                    enabledChildren++;
                    if (isNoneLink(child.get("link")) || !links.publishable(child.get("link"), null)) {
                        errors.add(new FieldErrorItem("items[" + i + "].children[" + j + "].link",
                                "子菜单「" + text(child, "label") + "」必须配置有效的已发布目标链接"));
                    }
                }
            }
            String label = text(item, "label");
            boolean megaTrigger = hasMega && isMegaTriggerLabel(label);
            boolean linkIsNone = isNoneLink(item.get("link"));
            if (enabledChildren == 0 && linkIsNone && !megaTrigger) {
                errors.add(new FieldErrorItem("items[" + i + "].link",
                        "无子菜单的导航项「" + label + "」必须配置有效链接"));
            } else if (!linkIsNone && !links.publishable(item.get("link"), null)) {
                errors.add(new FieldErrorItem("items[" + i + "].link",
                        "导航项「" + label + "」指向的目标内容不存在、尚未发布或类型不匹配"));
            }
        }
    }

    private boolean isMegaTriggerLabel(String label) {
        return label != null && (label.contains("数字供应链") || label.contains("产品"));
    }

    private void publishHome(JsonNode draft, List<FieldErrorItem> errors) {
        JsonNode hero = draft.get("hero");
        JsonNode items = hero == null ? null : hero.get("items");
        int validHero = 0;
        if (items != null && items.isArray()) {
            for (int i = 0; i < items.size(); i++) {
                JsonNode item = items.get(i);
                boolean enabled = item.get("enabled") == null || item.get("enabled").asBoolean(true);
                if (!enabled) continue;
                String path = "hero.items[" + i + "]";
                if (text(item, "title").isBlank()) {
                    errors.add(new FieldErrorItem(path + ".title", "首屏标题不能为空"));
                }
                if (item.get("desktopMediaId") == null || !item.get("desktopMediaId").isNumber()) {
                    errors.add(new FieldErrorItem(path + ".desktopMediaId", "启用首屏必须选择桌面端图片或视频"));
                }
                boolean hasBtnText = !text(item, "buttonText").isBlank();
                boolean hasLink = !isNoneLink(item.get("link"));
                if (hasBtnText != hasLink) {
                    errors.add(new FieldErrorItem(path + ".buttonText", "按钮文案与按钮链接须成对填写或同时留空"));
                }
                if (hasLink && !links.publishable(item.get("link"), null)) {
                    errors.add(new FieldErrorItem(path + ".link", "首屏按钮链接指向的目标内容尚未发布或不存在"));
                }
                validHero++;
            }
        }
        if (validHero == 0) {
            errors.add(new FieldErrorItem("hero.items", "正式上线至少需要 1 条有效首屏"));
        }

        JsonNode services = draft.get("services");
        if (services != null && bool(services, "enabled", true)) {
            JsonNode groups = services.get("groups");
            if (groups != null && groups.isArray()) {
                for (int i = 0; i < groups.size(); i++) {
                    JsonNode g = groups.get(i);
                    String path = "services.groups[" + i + "]";
                    if (!links.publishable(g.get("moreLink"), null)) {
                        errors.add(new FieldErrorItem(path + ".moreLink", "分组更多链接指向的目标尚未发布"));
                    }
                    String expectedType = text(g, "contentType").isEmpty() ? "PRODUCT" : text(g, "contentType");
                    checkPublishedContentIds(g.get("contentIds"), expectedType, path + ".contentIds", errors);
                }
            }
        }
        JsonNode features = draft.get("features");
        if (features != null && bool(features, "enabled", true)) {
            JsonNode fItems = features.get("items");
            if (fItems != null && fItems.isArray()) {
                for (int i = 0; i < fItems.size(); i++) {
                    JsonNode f = fItems.get(i);
                    String path = "features.items[" + i + "]";
                    if (text(f, "title").isBlank()) {
                        errors.add(new FieldErrorItem(path + ".title", "核心服务轮播标题不能为空"));
                    }
                    if (!isNoneLink(f.get("link")) && !links.publishable(f.get("link"), null)) {
                        errors.add(new FieldErrorItem(path + ".link", "核心服务轮播跳转链接指向的目标尚未发布"));
                    }
                }
            }
        }
        JsonNode cases = draft.get("cases");
        if (cases != null && bool(cases, "enabled", true)) {
            checkPublishedContentIds(cases.get("contentIds"), "CASE", "cases.contentIds", errors);
        }
        JsonNode customers = draft.get("customers");
        if (customers != null && bool(customers, "enabled", true)) {
            checkPublishedContentIds(customers.get("contentIds"), "CUSTOMER", "customers.contentIds", errors);
        }
        JsonNode news = draft.get("news");
        if (news != null && bool(news, "enabled", true) && "SELECTED".equals(text(news, "mode"))) {
            checkPublishedContentIds(news.get("contentIds"), "NEWS", "news.contentIds", errors);
        }
        JsonNode consultation = draft.get("consultation");
        if (consultation != null && bool(consultation, "enabled", true)) {
            JsonNode cLink = consultation.get("link");
            if (cLink != null && !cLink.isNull() && !isAllowedConsultationLink(cLink)) {
                errors.add(new FieldErrorItem("consultation.link", "咨询区仅允许「打开咨询表单」或「跳转联系我们页」"));
            }
            if (cLink != null && !cLink.isNull() && !links.publishable(cLink, null)) {
                errors.add(new FieldErrorItem("consultation.link", "咨询区链接目标未发布或无效"));
            }
        }
    }

    private void checkPublishedContentIds(JsonNode idsNode, String expectedType, String path,
                                          List<FieldErrorItem> errors) {
        if (idsNode == null || !idsNode.isArray() || idsNode.isEmpty()) return;
        Set<Long> ids = new LinkedHashSet<>();
        List<Long> ordered = new ArrayList<>();
        for (int i = 0; i < idsNode.size(); i++) {
            Long cid = idsNode.get(i).isNumber() ? idsNode.get(i).asLong() : parseLong(idsNode.get(i).asString());
            ordered.add(cid);
            if (cid != null) ids.add(cid);
        }
        Map<Long, ContentRow> publishedMap = new HashMap<>();
        for (ContentRow r : contents.findPublishedByIds(ids)) {
            publishedMap.put(r.id(), r);
        }
        for (int i = 0; i < ordered.size(); i++) {
            Long cid = ordered.get(i);
            if (cid == null) continue;
            ContentRow row = publishedMap.get(cid);
            if (row == null || !row.contentType().name().equals(expectedType)) {
                errors.add(new FieldErrorItem(path + "[" + i + "]",
                        "引用的内容 #" + cid + " 不存在、未发布或类型不匹配"));
            }
        }
    }

    // -------------------------------------------------- 校验辅助工具

    private boolean isNoneLink(JsonNode link) {
        if (link == null || link.isNull() || !link.isObject()) {
            return true;
        }
        String type = text(link, "type").toUpperCase(Locale.ROOT);
        return type.isEmpty() || "NONE".equals(type);
    }

    private void validateBodyHtmlMedia(String bodyHtml, String field, List<FieldErrorItem> errors) {
        if (bodyHtml == null || bodyHtml.isBlank()) {
            return;
        }
        ObjectNode wrapper = objectMapper.createObjectNode();
        wrapper.put("bodyHtml", bodyHtml);
        for (JsonRefs.MediaRef ref : JsonRefs.mediaRefs(wrapper)) {
            if (!mediaExists(ref.mediaId())) {
                errors.add(new FieldErrorItem(field, "正文中引用的素材 #" + ref.mediaId() + " 不存在或已删除"));
            }
        }
    }

    private String mediaOrLocalImageUrl(JsonNode node, String field, String path, String label,
                                        List<FieldErrorItem> errors) {
        String raw = limit(text(node, field), 500, path, label, errors);
        if (raw.isEmpty()) {
            return "";
        }
        if (raw.startsWith("/images/") && !containsControlOrAngle(raw) && !raw.contains("..")) {
            return raw;
        }
        return mediaOrExternalUrl(node, field, path, label, errors);
    }

    private String mediaOrExternalUrl(JsonNode node, String field, String path, String label,
                                      List<FieldErrorItem> errors) {
        String raw = limit(text(node, field), 500, path, label, errors);
        if (raw.isEmpty()) {
            return "";
        }
        Matcher m = CONTROLLED_MEDIA_URL.matcher(raw);
        if (m.matches()) {
            long id = Long.parseLong(m.group(1));
            try {
                MediaRow row = mediaService.require(id);
                return "/api/public/media/" + id + ("VIDEO".equalsIgnoreCase(row.mediaType()) ? "#video" : "");
            } catch (ApiException ex) {
                errors.add(new FieldErrorItem(path, label + "指向的素材 #" + id + " 不存在"));
                return "";
            }
        }
        if (isValidHttpUrl(raw)) {
            return raw;
        }
        errors.add(new FieldErrorItem(path, label + "仅允许站内素材地址或 http/https 链接"));
        return "";
    }

    private String internalOrExternalUrl(JsonNode node, String field, String path, String label,
                                         List<FieldErrorItem> errors) {
        String raw = limit(text(node, field), 500, path, label, errors);
        if (raw.isEmpty()) {
            return "";
        }
        if (raw.startsWith("/") && !raw.startsWith("//") && !containsControlOrAngle(raw)) {
            return raw;
        }
        if (isValidHttpUrl(raw)) {
            return raw;
        }
        errors.add(new FieldErrorItem(path, label + "仅允许站内路径或 http/https 链接"));
        return "";
    }

    private String safeColor(JsonNode node, String field, String path, String label, List<FieldErrorItem> errors) {
        String raw = limit(text(node, field), 30, path, label, errors);
        if (raw.isEmpty()) {
            return "";
        }
        if (!HEX_COLOR.matcher(raw).matches()) {
            errors.add(new FieldErrorItem(path, label + "需为十六进制颜色值（如 #2563eb）"));
            return "";
        }
        return raw;
    }

    private boolean isValidHttpUrl(String raw) {
        if (containsControlOrAngle(raw)) {
            return false;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        try {
            URI uri = URI.create(raw);
            return uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean containsControlOrAngle(String raw) {
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c <= 0x1F || c == 0x7F || c == '<' || c == '>' || c == '"' || c == '\'') {
                return true;
            }
        }
        return false;
    }

    private ObjectNode linkOrNull(JsonNode linkNode, String path, String label, List<FieldErrorItem> errors) {
        if (linkNode == null || linkNode.isNull() || !linkNode.isObject()) {
            return null;
        }
        LinkResolver.SeedErrors seed = new LinkResolver.SeedErrors();
        ObjectNode node = links.normalize(linkNode, path, label, seed);
        errors.addAll(seed.items());
        return node;
    }

    private Long mediaId(JsonNode node, String path, String label, List<FieldErrorItem> errors) {
        if (node == null || node.isNull()) {
            return null;
        }
        Long id = node.isNumber() ? node.asLong() : parseLong(node.asString());
        if (id == null || id <= 0) {
            return null;
        }
        if (!mediaExists(id)) {
            errors.add(new FieldErrorItem(path, label + "不存在，请重新选择"));
            return null;
        }
        return id;
    }

    private boolean mediaExists(long id) {
        try {
            mediaService.require(id);
            return true;
        } catch (ApiException ex) {
            return false;
        }
    }

    private ArrayNode idArray(JsonNode source, String path, int max, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || !source.isArray()) {
            return result;
        }
        if (source.size() > max) {
            errors.add(new FieldErrorItem(path, "最多选择 " + max + " 项"));
        }
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < Math.min(source.size(), max); i++) {
            JsonNode node = source.get(i);
            Long id = node.isNumber() ? node.asLong() : parseLong(node.asString());
            if (id != null && id > 0 && seen.add(id)) {
                result.add(id);
            }
        }
        return result;
    }

    private Long parseLong(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String stableKey(JsonNode item, String prefix, String fallback,
                            Set<String> used, String path, List<FieldErrorItem> errors) {
        String key = text(item, "key");
        if (key.isEmpty() || !key.matches("^[a-z0-9-]{4,40}$") || used.contains(key)) {
            key = fallback + "-" + Integer.toHexString(ThreadLocalRandom.current().nextInt(0x10000, 0xfffff));
            while (used.contains(key)) {
                key = prefix + "-" + Integer.toHexString(ThreadLocalRandom.current().nextInt(0x10000, 0xfffff));
            }
        }
        used.add(key);
        return key;
    }

    private int sortOrder(JsonNode item, String path, List<FieldErrorItem> errors) {
        int value = intValue(item, "sortOrder", 100);
        return (value < 0 || value > 9999) ? 100 : value;
    }

    private int intValue(JsonNode node, String field, int fallback) {
        if (node == null) return fallback;
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return fallback;
        return value.isNumber() ? value.asInt() : fallback;
    }

    private boolean bool(JsonNode node, String field, boolean fallback) {
        if (node == null) return fallback;
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? fallback : value.asBoolean(fallback);
    }

    private String externalOrEmpty(JsonNode node, String field, String path, String label,
                                    List<FieldErrorItem> errors) {
        String url = text(node, field).trim();
        if (url.isEmpty()) return "";
        if (url.length() > 500 || !isValidHttpUrl(url)) {
            errors.add(new FieldErrorItem(path, label + "必须是 http/https 完整地址"));
            return "";
        }
        return url;
    }

    private String text(JsonNode node, String field) {
        if (node == null) return "";
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return "";
        return value.isString() ? value.asString().trim() : value.asString();
    }

    private String limit(String value, int max, String path, String label, List<FieldErrorItem> errors) {
        if (value.length() > max) {
            errors.add(new FieldErrorItem(path, label + "不能超过 " + max + " 字"));
        }
        return value;
    }
}

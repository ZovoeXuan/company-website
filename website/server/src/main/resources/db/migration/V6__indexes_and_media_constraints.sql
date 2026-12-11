-- 阶段 8：补齐后台分页排序与审计复合索引，并恢复图片 5MB/像素严格 CHECK 约束
-- 注意：MySQL 8.4 支持直接重建 CHECK 约束与创建复合索引

ALTER TABLE cms_media
    DROP CHECK ck_media_size,
    DROP CHECK ck_media_pixels;

ALTER TABLE cms_media
    ADD CONSTRAINT ck_media_size CHECK (
        (media_type = 'IMAGE' AND byte_size BETWEEN 1 AND 5242880)
        OR (media_type = 'VIDEO' AND byte_size BETWEEN 1 AND 52428800)
    ),
    ADD CONSTRAINT ck_media_pixels CHECK (
        (media_type = 'VIDEO' AND width = 0 AND height = 0)
        OR (media_type = 'IMAGE' AND width >= 1 AND height >= 1
            AND CAST(width AS DECIMAL(20, 0)) * height <= 20000000)
    );

CREATE INDEX idx_content_admin_list
    ON cms_content (deleted, content_type, updated_at DESC, id DESC);

CREATE INDEX idx_content_recent_pub
    ON cms_content (deleted, publication_status, published_at DESC, id DESC);

CREATE INDEX idx_category_admin_list
    ON cms_category (deleted, category_type, updated_at DESC, id DESC);

CREATE INDEX idx_audit_action_time
    ON sys_audit_log (action, created_at DESC, id DESC);

CREATE INDEX idx_media_type_time
    ON cms_media (deleted, media_type, created_at DESC, id DESC);

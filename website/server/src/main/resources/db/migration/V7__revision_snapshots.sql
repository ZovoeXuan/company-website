-- V7: 已发布历史版本快照表（保留最近 4 条：当前线上版 + 前 3 次可复原历史版）

CREATE TABLE cms_revision (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  target_kind   VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'CONFIG | CONTENT',
  target_id     BIGINT UNSIGNED NOT NULL,
  target_key    VARCHAR(64) NOT NULL COMMENT 'CONFIG key or CONTENT type',
  version_no    INT UNSIGNED NOT NULL,
  title         VARCHAR(120) NOT NULL DEFAULT '',
  snapshot_json JSON NOT NULL,
  published_by  BIGINT UNSIGNED NULL,
  published_at  DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_revision_target (target_kind, target_id, id DESC),
  CONSTRAINT fk_revision_published_by FOREIGN KEY (published_by) REFERENCES sys_user (id),
  CONSTRAINT ck_revision_kind CHECK (target_kind IN ('CONFIG', 'CONTENT')),
  CONSTRAINT ck_revision_snapshot_object CHECK (JSON_TYPE(snapshot_json) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='已发布历史版本快照（保留最近版本供前3次复原）';

INSERT INTO cms_revision (target_kind, target_id, target_key, version_no, title, snapshot_json, published_by, published_at)
SELECT 'CONFIG',
       id,
       config_key,
       published_version,
       CASE config_key
         WHEN 'HOME' THEN '官网首页'
         WHEN 'NAVIGATION' THEN '顶栏导航与下拉菜单'
         WHEN 'SITE' THEN '品牌标识、页脚与服务页'
         WHEN 'ABOUT' THEN '关于我们'
         WHEN 'CONTACT' THEN '联系我们与在线留资'
         WHEN 'PRIVACY' THEN '隐私说明协议'
         ELSE '站点配置'
       END,
       published_json,
       published_by,
       COALESCE(published_at, updated_at)
FROM cms_config
WHERE publication_status = 'PUBLISHED'
  AND published_json IS NOT NULL
  AND published_version IS NOT NULL
  AND deleted = 0;

INSERT INTO cms_revision (target_kind, target_id, target_key, version_no, title, snapshot_json, published_by, published_at)
SELECT 'CONTENT',
       id,
       content_type,
       published_version,
       COALESCE(published_title, ''),
       published_json,
       published_by,
       COALESCE(published_at, updated_at)
FROM cms_content
WHERE publication_status = 'PUBLISHED'
  AND published_json IS NOT NULL
  AND published_version IS NOT NULL
  AND deleted = 0;

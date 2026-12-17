-- V9: CC Switch 风格多模型配置表、对话日志已转 FAQ 追踪、以及存量英文知识文档标题中文化

CREATE TABLE ai_model_provider (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    name               VARCHAR(80) NOT NULL,
    remark             VARCHAR(200) NULL,
    protocol_type      VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'OPENAI',
    base_url           VARCHAR(500) NOT NULL,
    use_full_url       TINYINT UNSIGNED NOT NULL DEFAULT 0,
    api_key_encrypted  TEXT NULL,
    api_key_masked     VARCHAR(64) NULL,
    default_model      VARCHAR(120) NOT NULL,
    embedding_model    VARCHAR(120) NULL,
    advanced_json      JSON NULL,
    is_active          TINYINT UNSIGNED NOT NULL DEFAULT 0,
    last_test_status   VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
    last_test_latency_ms INT UNSIGNED NULL,
    lock_version       INT UNSIGNED NOT NULL DEFAULT 0,
    created_by         BIGINT UNSIGNED NULL,
    updated_by         BIGINT UNSIGNED NULL,
    created_at         DATETIME(3) NOT NULL,
    updated_at         DATETIME(3) NOT NULL,
    deleted            TINYINT UNSIGNED NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_ai_provider_active (deleted, is_active, updated_at DESC),
    CONSTRAINT fk_ai_provider_created_by FOREIGN KEY (created_by) REFERENCES sys_user (id),
    CONSTRAINT fk_ai_provider_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user (id),
    CONSTRAINT ck_ai_provider_protocol CHECK (protocol_type IN ('OPENAI', 'CUSTOM')),
    CONSTRAINT ck_ai_provider_full_url CHECK (use_full_url IN (0, 1)),
    CONSTRAINT ck_ai_provider_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_ai_provider_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT ck_ai_provider_test_status CHECK (last_test_status IS NULL OR last_test_status IN ('SUCCESS', 'FAILED')),
    CONSTRAINT ck_ai_provider_adv_obj CHECK (advanced_json IS NULL OR JSON_TYPE(advanced_json) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI 多模型供应商配置（AES-GCM 加密 Key，支持一键热切换）';

-- 为访客需求池增加「已转 FAQ」持久化关联字段
ALTER TABLE ai_chat_log
    ADD COLUMN converted_faq_doc_id BIGINT UNSIGNED NULL AFTER feedback,
    ADD KEY idx_ai_chat_log_faq (converted_faq_doc_id);

-- 将存量英文文件名手动文档标题更新为易读的中文业务标题
UPDATE ai_kb_document SET title = '鑫链数字供应链管理系统全景手册' WHERE title = '01-supply-chain-system' AND deleted = 0;
UPDATE ai_kb_document SET title = '鑫链科技公司简介与标杆客户案例' WHERE title = '02-company-and-benchmarks' AND deleted = 0;
UPDATE ai_kb_document SET title = 'W300 融合定位智能手表与工业物联 AI 声纹质检' WHERE title = '03-w300-watch-and-ai-iot' AND deleted = 0;
UPDATE ai_kb_document SET title = '售前常见问答（FAQ）与业务服务边界' WHERE title = '04-sales-faq-and-boundaries' AND deleted = 0;

-- 将存量英文 slug 数字供应链专题页文档标题更新为中文业务标题
UPDATE ai_kb_document SET title = '打造数字供应链体系' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'supply-chain' AND deleted = 0;
UPDATE ai_kb_document SET title = '数字供应链顶层方案设计' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'top-design' AND deleted = 0;
UPDATE ai_kb_document SET title = '端到端无纸化落地实施' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'paperless' AND deleted = 0;
UPDATE ai_kb_document SET title = '全链路可视化协同能力' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'visual' AND deleted = 0;
UPDATE ai_kb_document SET title = '物联网感知与设备健康监控' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'iot-sensing' AND deleted = 0;
UPDATE ai_kb_document SET title = '在途全程跟踪与异常预警' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'in-transit-tracking' AND deleted = 0;
UPDATE ai_kb_document SET title = '企业级数智化底座' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'digitization' AND deleted = 0;
UPDATE ai_kb_document SET title = '工厂园区能耗监测与碳排管理' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'energy-monitoring' AND deleted = 0;
UPDATE ai_kb_document SET title = '智能数据分析与运营决策' WHERE source_content_type = 'SERVICE_PAGE' AND source_content_id = 'data-decision' AND deleted = 0;

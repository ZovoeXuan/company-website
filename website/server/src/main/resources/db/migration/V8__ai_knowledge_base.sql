-- V8: AI 知识库、智能体配置、对话日志与留资来源 AI_AGENT 扩展

ALTER TABLE cms_lead
    DROP CHECK ck_lead_source_position,
    ADD CONSTRAINT ck_lead_source_position CHECK (
        source_position IN (
            'HOME_HERO',
            'HOME_BOTTOM',
            'PRODUCT_DETAIL',
            'SOLUTION_DETAIL',
            'CASE_DETAIL',
            'CONTACT',
            'FLOATING',
            'NAVIGATION',
            'FOOTER',
            'OTHER_CTA',
            'AI_AGENT'
        )
    );

CREATE TABLE ai_agent_config (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    config_key         VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'DEFAULT',
    draft_json         JSON NOT NULL,
    published_json     JSON NULL,
    publication_status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'UNPUBLISHED',
    draft_version      INT UNSIGNED NOT NULL DEFAULT 1,
    published_version  INT UNSIGNED NULL,
    lock_version       INT UNSIGNED NOT NULL DEFAULT 0,
    published_at       DATETIME(3) NULL,
    published_by       BIGINT UNSIGNED NULL,
    created_at         DATETIME(3) NOT NULL,
    updated_at         DATETIME(3) NOT NULL,
    created_by         BIGINT UNSIGNED NULL,
    updated_by         BIGINT UNSIGNED NULL,
    deleted            TINYINT UNSIGNED NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_agent_config_key (config_key),
    CONSTRAINT fk_ai_agent_config_pub_by FOREIGN KEY (published_by) REFERENCES sys_user (id),
    CONSTRAINT ck_ai_agent_config_status CHECK (publication_status IN ('UNPUBLISHED', 'PUBLISHED')),
    CONSTRAINT ck_ai_agent_config_draft_obj CHECK (JSON_TYPE(draft_json) = 'OBJECT'),
    CONSTRAINT ck_ai_agent_config_pub_obj CHECK (published_json IS NULL OR JSON_TYPE(published_json) = 'OBJECT')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI 智能体配置单例（草稿与发布隔离）';

CREATE TABLE ai_kb_document (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    title               VARCHAR(160) NOT NULL,
    doc_type            VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'MANUAL',
    category_tag        VARCHAR(60) NOT NULL DEFAULT '产品能力',
    source_key          VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NULL,
    source_content_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    source_content_id   VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    raw_content         LONGTEXT NOT NULL,
    enabled             TINYINT UNSIGNED NOT NULL DEFAULT 1,
    chunk_count         INT UNSIGNED NOT NULL DEFAULT 0,
    sync_status         VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',
    last_error          VARCHAR(500) NULL,
    lock_version        INT UNSIGNED NOT NULL DEFAULT 0,
    created_by          BIGINT UNSIGNED NULL,
    updated_by          BIGINT UNSIGNED NULL,
    created_at          DATETIME(3) NOT NULL,
    updated_at          DATETIME(3) NOT NULL,
    deleted             TINYINT UNSIGNED NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_kb_doc_source_key (source_key),
    KEY idx_ai_kb_doc_list (deleted, enabled, doc_type, updated_at DESC),
    KEY idx_ai_kb_doc_source (source_content_type, source_content_id, deleted),
    CONSTRAINT fk_ai_kb_doc_created_by FOREIGN KEY (created_by) REFERENCES sys_user (id),
    CONSTRAINT fk_ai_kb_doc_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user (id),
    CONSTRAINT ck_ai_kb_doc_type CHECK (doc_type IN ('MANUAL', 'FAQ', 'CMS_SYNC')),
    CONSTRAINT ck_ai_kb_doc_status CHECK (sync_status IN ('PENDING', 'READY', 'FAILED')),
    CONSTRAINT ck_ai_kb_doc_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT ck_ai_kb_doc_deleted CHECK (deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI 知识库文档（手动/FAQ/CMS 同步）';

CREATE TABLE ai_kb_chunk (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    document_id     BIGINT UNSIGNED NOT NULL,
    chunk_index     INT UNSIGNED NOT NULL,
    heading         VARCHAR(200) NOT NULL DEFAULT '',
    content         TEXT NOT NULL,
    char_count      INT UNSIGNED NOT NULL DEFAULT 0,
    embedding_model VARCHAR(100) NULL,
    embedding_json  JSON NULL,
    created_at      DATETIME(3) NOT NULL,
    updated_at      DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_kb_chunk_doc_idx (document_id, chunk_index),
    KEY idx_ai_kb_chunk_doc (document_id),
    FULLTEXT KEY idx_chunk_content_ft (content) WITH PARSER ngram,
    CONSTRAINT fk_ai_kb_chunk_doc FOREIGN KEY (document_id) REFERENCES ai_kb_document (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI 知识库切片与可选向量 JSON';

CREATE TABLE ai_chat_log (
    id                     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id             VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_query             VARCHAR(1000) NOT NULL,
    assistant_reply        TEXT NOT NULL,
    hit_status             VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    matched_chunk_ids_json JSON NULL,
    recommended_cards_json JSON NULL,
    latency_ms             INT UNSIGNED NOT NULL DEFAULT 0,
    feedback               VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL,
    client_ip_hash         VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at             DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_chat_log_created (created_at DESC, id DESC),
    KEY idx_ai_chat_log_status (hit_status, created_at DESC),
    KEY idx_ai_chat_log_session (session_id, id DESC),
    CONSTRAINT ck_ai_chat_log_status CHECK (hit_status IN ('HIT', 'LOW_CONFIDENCE', 'OUT_OF_SCOPE', 'ERROR')),
    CONSTRAINT ck_ai_chat_log_feedback CHECK (feedback IS NULL OR feedback IN ('UP', 'DOWN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='AI 匿名问答日志与访客需求池';

INSERT INTO ai_agent_config (
    config_key,
    draft_json,
    published_json,
    publication_status,
    draft_version,
    published_version,
    lock_version,
    published_at,
    created_at,
    updated_at,
    deleted
) VALUES (
    'DEFAULT',
    CAST('{
      "enabled": true,
      "defaultMode": "HYBRID",
      "theme": "light",
      "agentName": "鑫链科技 AI 顾问",
      "welcomeTitle": "您好，我是鑫链科技 AI 顾问",
      "welcomeSubtitle": "围绕数字供应链、智慧仓储运输、W300 智能手表与 AI 声纹质检，为您提供基于真实落地方案的选型建议。",
      "voiceEnabled": true,
      "quickPrompts": [
        "我想搭建一套供应链数字化管理系统",
        "W300 智能手表有哪些核心能力与应用场景？",
        "你们的 AI 声纹质检适合哪些产线？",
        "想了解珠海港环通等标杆案例与实施周期"
      ],
      "personaPrompt": "你是鑫链科技官方 AI 顾问，采用专业友好型语气并能根据访客表达自适应调整专业深度。表达简洁、重点明确，先确认访客目标再给出可执行建议。必须严格基于提供的鑫链科技知识库内容作答；对于超出公司业务范围的问题（如通用财务报税、纯 C 端零售小程序等），礼貌说明边界，绝不胡编功能或乱承诺报价。",
      "fallbackMessage": "感谢咨询！鑫链科技专注于数字供应链管理系统、智慧仓储与运输调度、W300 融合定位智能手表及工业物联 AI 声纹质检等领域。您提到的需求超出我们当前核心业务范围，如需了解供应链数字化或工业物联方案，欢迎随时告知您的业务场景或预约顾问沟通。",
      "rag": {
        "topK": 5,
        "minScore": 0.25
      },
      "protocolMode": "OPENAI_COMPAT",
      "presetProvider": "OPENAI",
      "customBaseUrl": "",
      "customChatPath": "/v1/chat/completions",
      "customEmbeddingPath": "/v1/embeddings",
      "customChatModel": "",
      "customEmbeddingModel": "",
      "customHeadersJson": "{}",
      "customRequestTemplate": "",
      "customDeltaJsonPath": "choices[0].delta.content",
      "customEmbeddingJsonPath": "data[0].embedding"
    }' AS JSON),
    CAST('{
      "enabled": true,
      "defaultMode": "HYBRID",
      "theme": "light",
      "agentName": "鑫链科技 AI 顾问",
      "welcomeTitle": "您好，我是鑫链科技 AI 顾问",
      "welcomeSubtitle": "围绕数字供应链、智慧仓储运输、W300 智能手表与 AI 声纹质检，为您提供基于真实落地方案的选型建议。",
      "voiceEnabled": true,
      "quickPrompts": [
        "我想搭建一套供应链数字化管理系统",
        "W300 智能手表有哪些核心能力与应用场景？",
        "你们的 AI 声纹质检适合哪些产线？",
        "想了解珠海港环通等标杆案例与实施周期"
      ],
      "personaPrompt": "你是鑫链科技官方 AI 顾问，采用专业友好型语气并能根据访客表达自适应调整专业深度。表达简洁、重点明确，先确认访客目标再给出可执行建议。必须严格基于提供的鑫链科技知识库内容作答；对于超出公司业务范围的问题（如通用财务报税、纯 C 端零售小程序等），礼貌说明边界，绝不胡编功能或乱承诺报价。",
      "fallbackMessage": "感谢咨询！鑫链科技专注于数字供应链管理系统、智慧仓储与运输调度、W300 融合定位智能手表及工业物联 AI 声纹质检等领域。您提到的需求超出我们当前核心业务范围，如需了解供应链数字化或工业物联方案，欢迎随时告知您的业务场景或预约顾问沟通。",
      "rag": {
        "topK": 5,
        "minScore": 0.25
      },
      "protocolMode": "OPENAI_COMPAT",
      "presetProvider": "OPENAI",
      "customBaseUrl": "",
      "customChatPath": "/v1/chat/completions",
      "customEmbeddingPath": "/v1/embeddings",
      "customChatModel": "",
      "customEmbeddingModel": "",
      "customHeadersJson": "{}",
      "customRequestTemplate": "",
      "customDeltaJsonPath": "choices[0].delta.content",
      "customEmbeddingJsonPath": "data[0].embedding"
    }' AS JSON),
    'PUBLISHED',
    1,
    1,
    0,
    UTC_TIMESTAMP(3),
    UTC_TIMESTAMP(3),
    UTC_TIMESTAMP(3),
    0
);

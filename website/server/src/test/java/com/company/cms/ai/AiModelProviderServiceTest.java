package com.company.cms.ai;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.controller.AdminAiProviderController;
import com.company.cms.ai.dto.AiProviderRequest;
import com.company.cms.ai.repository.AiModelProviderRepository;
import com.company.cms.ai.repository.AiModelProviderRow;
import com.company.cms.ai.service.AiModelProviderService;
import com.company.cms.ai.service.AiProtocolClient;
import com.company.cms.ai.service.CmsKnowledgeSyncService;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.system.RoleCode;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.lead.LeadCrypto;
import com.company.cms.system.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiModelProviderServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final LeadCrypto crypto = new LeadCrypto(
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()),
            Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes())
    );
    private final AiProperties properties = new AiProperties();
    private final AiProtocolClient protocolClient = new AiProtocolClient(properties, objectMapper);

    @Test
    void encryptsAndMasksApiKeyWithoutExposingPlaintext() {
        String raw = "sk-proj-secret-abcdef1234";
        String enc = crypto.encryptSecret(raw);
        assertNotNull(enc);
        assertNotEquals(raw, enc);
        assertFalse(enc.contains("secret"));
        assertEquals(raw, crypto.decryptSecret(enc));

        assertEquals("sk-****1234", AiModelProviderService.maskApiKey(raw));
        assertEquals("****", AiModelProviderService.maskApiKey("short"));
        assertNull(AiModelProviderService.maskApiKey("   "));
    }

    @Test
    void validatesBaseUrlSchemeAndBlocksMetadataAddresses() {
        assertEquals("https://api.openai.com/v1", AiModelProviderService.validateBaseUrl("https://api.openai.com/v1"));
        assertEquals("http://127.0.0.1:11434", AiModelProviderService.validateBaseUrl("http://127.0.0.1:11434"));

        assertThrows(ApiException.class, () -> AiModelProviderService.validateBaseUrl("ftp://example.com"));
        assertThrows(ApiException.class, () -> AiModelProviderService.validateBaseUrl("http://169.254.169.254/latest/meta-data"));
        assertThrows(ApiException.class, () -> AiModelProviderService.validateBaseUrl("http://0.0.0.0:8080"));
    }

    @Test
    void resolvesModelsUrlForStandardAndFullUrls() {
        assertEquals("https://api.openai.com/v1/models",
                AiProtocolClient.resolveModelsUrl("https://api.openai.com", false));
        assertEquals("https://api.openai.com/v1/models",
                AiProtocolClient.resolveModelsUrl("https://api.openai.com/v1/", false));
        assertEquals("https://ark.cn-beijing.volces.com/api/v3/models",
                AiProtocolClient.resolveModelsUrl("https://ark.cn-beijing.volces.com/api/v3", false));
        assertEquals("https://gateway.example.com/v1/models",
                AiProtocolClient.resolveModelsUrl("https://gateway.example.com/v1/chat/completions", true));
    }

    @Test
    void preservesExistingApiKeyOnBlankUpdateAndBlocksDeletingActiveProvider() {
        AiModelProviderRepository repo = mock(AiModelProviderRepository.class);
        AuditLogService audit = mock(AuditLogService.class);
        AiModelProviderService service = new AiModelProviderService(
                repo, crypto, protocolClient, properties, audit, objectMapper);

        String originalEncrypted = crypto.encryptSecret("sk-original-9999");
        AiModelProviderRow existing = new AiModelProviderRow(
                1L, "主力模型", "备注", "OPENAI", "https://api.openai.com", false,
                originalEncrypted, "sk-****9999", "gpt-4o-mini", null,
                objectMapper.createObjectNode(), true, "SUCCESS", 210, 0,
                LocalDateTime.now(), LocalDateTime.now()
        );
        when(repo.findById(1L)).thenReturn(Optional.of(existing));
        when(repo.update(eq(1L), any(), any(), any(), any(), anyBoolean(),
                eq(originalEncrypted), eq("sk-****9999"), eq("gpt-4o"), any(), any(), eq(0), eq(1L)))
                .thenReturn(1);

        CmsPrincipal admin = new CmsPrincipal(1L, "admin", "系统管理员", RoleCode.ADMIN, "hash", true);
        Map<String, Object> updated = service.update(1L, new AiProviderRequest(
                "主力模型", "新备注", "OPENAI", "https://api.openai.com", false,
                "", false, "gpt-4o", "", null, false, 0
        ), admin);

        assertEquals("sk-****9999", updated.get("apiKeyMasked"));
        assertFalse(updated.containsKey("apiKeyEncrypted"));
        verify(repo).update(eq(1L), eq("主力模型"), eq("新备注"), eq("OPENAI"),
                eq("https://api.openai.com"), eq(false), eq(originalEncrypted), eq("sk-****9999"),
                eq("gpt-4o"), eq(null), any(), eq(0), eq(1L));

        ApiException ex = assertThrows(ApiException.class, () -> service.delete(1L, admin));
        assertEquals(ErrorCode.REFERENCED, ex.code());
    }

    @Test
    void providerControllerRequiresAdminRoleAndResolvesChineseServiceTitles() {
        PreAuthorize ann = AdminAiProviderController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(ann);
        assertEquals("hasRole('ADMIN')", ann.value());

        assertEquals("全链路可视化协同能力", CmsKnowledgeSyncService.resolveServicePageTitle("visual", objectMapper.createObjectNode()));
        assertEquals("智能数据分析与运营决策", CmsKnowledgeSyncService.resolveServicePageTitle("data-decision", objectMapper.createObjectNode()));
    }
}

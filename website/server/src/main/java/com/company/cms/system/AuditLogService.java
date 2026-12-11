package com.company.cms.system;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 审计写入：
 * - 成功业务操作与日志同事务提交（由调用方事务保证）；
 * - 失败审计使用 REQUIRES_NEW 独立事务，确保业务异常回滚时仍能持久化安全/失败记录（§12.2）。
 */
@Service
public class AuditLogService {

    private final AuditLogRepository repository;

    public AuditLogService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void success(Long actorId, String action, String targetType, Long targetId, String summary) {
        record(actorId, action, targetType, targetId, null, null, "SUCCESS", summary);
    }

    public void success(Long actorId, String action, String targetType, Long targetId,
                        Integer draftVersion, Integer publishedVersion, String summary) {
        record(actorId, action, targetType, targetId, draftVersion, publishedVersion, "SUCCESS", summary);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failure(Long actorId, String action, String targetType, Long targetId, String summary) {
        record(actorId, action, targetType, targetId, null, null, "FAILURE", summary);
    }

    private void record(Long actorId, String action, String targetType, Long targetId,
                        Integer draftVersion, Integer publishedVersion,
                        String result, String summary) {
        String requestId = MDC.get("requestId");
        repository.insert(actorId, action, targetType, targetId, draftVersion, publishedVersion,
                requestId == null ? "unknown" : requestId, result, summary);
    }
}

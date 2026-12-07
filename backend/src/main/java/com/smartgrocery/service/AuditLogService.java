package com.smartgrocery.service;

public interface AuditLogService {
    void record(Long actorUserId, String action, String entityName, Long entityId, String details);
}

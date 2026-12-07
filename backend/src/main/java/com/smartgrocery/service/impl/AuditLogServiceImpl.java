package com.smartgrocery.service.impl;

import com.smartgrocery.entity.AuditLog;
import com.smartgrocery.entity.User;
import com.smartgrocery.repository.AuditLogRepository;
import com.smartgrocery.repository.UserRepository;
import com.smartgrocery.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public void record(Long actorUserId, String action, String entityName, Long entityId, String details) {
        User actor = actorUserId != null ? userRepository.findById(actorUserId).orElse(null) : null;

        AuditLog entry = AuditLog.builder()
                .user(actor)
                .action(action)
                .entityName(entityName)
                .entityId(entityId)
                .details(details)
                .build();

        auditLogRepository.save(entry);
    }
}

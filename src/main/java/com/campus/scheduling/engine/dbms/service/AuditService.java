package com.campus.scheduling.engine.dbms.service;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.query.AuditLogSearchCriteria;
import com.campus.scheduling.engine.dbms.query.AuditLogSpecifications;
import com.campus.scheduling.engine.dbms.repository.AuditLogRepository;
import com.campus.scheduling.engine.dbms.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * E4 audit logging.
 *
 * <ul>
 *   <li>{@link #record} joins the caller's transaction (it must exist), so the audit row and the
 *       business change are atomic.</li>
 *   <li>{@link #recordIndependently} commits in its own transaction and survives a rollback of
 *       the caller.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    static final int MAX_REASON_LENGTH = 500;
    static final int MAX_METADATA_LENGTH = 4000;
    private static final String TRUNCATED_METADATA = "{\"truncated\":true}";

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository,
                        UserRepository userRepository,
                        ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Records an audit entry in the caller's transaction.
     *
     * @param actorId  id of the acting user, or {@code null} for a system-initiated action
     * @param metadata JSON string, for example from {@link #toMetadata(Map)}; may be {@code null}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditLog record(Long actorId, AuditAction action, String entityType, Long entityId,
                           String reason, String metadata) {
        return persist(actorId, action, entityType, entityId, reason, metadata);
    }

    /**
     * Records an audit entry in a new, independent transaction that commits even if the caller's
     * transaction later rolls back (for example, a rejected priority override).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog recordIndependently(Long actorId, AuditAction action, String entityType, Long entityId,
                                        String reason, String metadata) {
        return persist(actorId, action, entityType, entityId, reason, metadata);
    }

    /**
     * Serializes key/value details to the JSON string stored in the audit {@code metadata} column.
     *
     * @return JSON, {@code null} for empty input, or a truncation marker if the JSON is too long
     */
    public String toMetadata(Map<String, ?> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        try {
            String json = objectMapper.writeValueAsString(values);
            return json.length() <= MAX_METADATA_LENGTH ? json : TRUNCATED_METADATA;
        } catch (JsonProcessingException ex) {
            log.warn("Could not serialize audit metadata: {}", ex.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Paged audit-log search, newest-first ordering is up to the caller's {@link Pageable}.
     * Callers must restrict sortable properties.
     */
    public Page<AuditLog> search(AuditLogSearchCriteria criteria, Pageable pageable) {
        return auditLogRepository.findAll(AuditLogSpecifications.matching(criteria), pageable);
    }

    private AuditLog persist(Long actorId, AuditAction action, String entityType, Long entityId,
                             String reason, String metadata) {
        User actor = actorId == null ? null : userRepository.getReferenceById(actorId);
        AuditLog entry = new AuditLog(actor, action, entityType, entityId,
                truncate(reason, MAX_REASON_LENGTH), truncate(metadata, MAX_METADATA_LENGTH));
        return auditLogRepository.save(entry);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
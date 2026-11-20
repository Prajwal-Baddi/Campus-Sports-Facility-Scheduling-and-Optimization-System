
package com.campus.scheduling.engine.wt.service;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.dbms.query.AuditLogSearchCriteria;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.wt.dto.AuditLogResponse;

/**
 * E1 audit-log queries.
 */
@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditService auditService;

    public AuditQueryService(AuditService auditService) {
        this.auditService = auditService;
    }

    public PageResponse<AuditLogResponse> search(AuditLogSearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(auditService.search(criteria, pageable), AuditLogResponse::from);
    }
}

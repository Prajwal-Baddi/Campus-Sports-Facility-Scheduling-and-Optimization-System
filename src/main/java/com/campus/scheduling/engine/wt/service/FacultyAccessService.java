package com.campus.scheduling.engine.wt.service;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.common.response.PageResponse;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.repository.UserRepository;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.wt.dto.FacultyAccessResponse;

@Service
@Transactional(readOnly = true)
public class FacultyAccessService {

    private final UserRepository users;
    private final AuditService audit;

    public FacultyAccessService(UserRepository users, AuditService audit) {
        this.users = users;
        this.audit = audit;
    }

    public PageResponse<FacultyAccessResponse> list(String search, Pageable pageable) {
        String term = search == null ? "" : search.strip();
        Page<User> result = term.isEmpty() ? users.findAll(pageable)
                : users.findByNameContainingIgnoreCaseOrEmailContainingIgnoreCase(term, term, pageable);
        return PageResponse.from(result, FacultyAccessResponse::from);
    }

    @Transactional
    public FacultyAccessResponse decide(String email, boolean approved, String reason, long actorId) {
        User user = users.findByEmailForUpdate(User.normalizeEmail(email))
                .orElseThrow(() -> new ResourceNotFoundException("No account matches that email."));
        Role previousRole = user.getAssignedRole();
        if (previousRole.isAdmin() || (approved && !user.isActive())) {
            throw new OperationNotPermittedException("Faculty access changes are unavailable for this account.");
        }
        boolean previouslyApproved = user.isFacultyApproved();
        user.setFacultyAccess(approved);
        Role nextRole = user.getAssignedRole();
        if (previousRole != nextRole || previouslyApproved != approved) {
            audit.record(actorId, AuditAction.FACULTY_ACCESS_CHANGED, AuditLog.ENTITY_USER,
                    user.getId(), reason.strip(), audit.toMetadata(Map.of(
                            "previousRole", previousRole.name(),
                            "role", nextRole.name(),
                            "previouslyApproved", previouslyApproved,
                            "approved", approved)));
        }
        return FacultyAccessResponse.from(user);
    }
}

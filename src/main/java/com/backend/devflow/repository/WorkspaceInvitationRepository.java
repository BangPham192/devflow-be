package com.backend.devflow.repository;

import com.backend.devflow.models.WorkspaceInvitation;
import com.backend.devflow.models.WorkspaceInvitationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WorkspaceInvitationRepository extends JpaRepository<WorkspaceInvitation, Long> {
    WorkspaceInvitation findByPublicId(UUID invitationId);

    Page<WorkspaceInvitation> findByWorkspaceIdAndStatusAndExpiresAtAfter(Long workspaceId,
        WorkspaceInvitationStatus status, LocalDateTime expiresAt, Pageable pageable);

    Optional<WorkspaceInvitation> findByWorkspaceIdAndPublicId(Long workspaceId, UUID invitationId);
    boolean existsByWorkspaceIdAndEmailAndStatusAndExpiresAtAfter(Long workspaceId,
        String email, WorkspaceInvitationStatus status, LocalDateTime expiresAt);

    Optional<WorkspaceInvitation> findByTokenHash(String tokenHash);
}

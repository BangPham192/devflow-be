package com.backend.devflow.dtos;

import com.backend.devflow.models.WorkspaceInvitationStatus;
import com.backend.devflow.models.WorkspaceRole;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class WorkspaceInvitationDto {
    private UUID id;
    private String email;
    private WorkspaceRole roleName;
    private WorkspaceInvitationStatus invitationStatus;
    private UserDto inviter;
    private LocalDateTime expiresAt;
    private LocalDateTime createdDate;
}

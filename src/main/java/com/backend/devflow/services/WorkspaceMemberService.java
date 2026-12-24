package com.backend.devflow.services;

import com.backend.devflow.dtos.WorkspaceMemberDto;
import com.backend.devflow.exception.ExceptionHelper;
import com.backend.devflow.mapper.WorkspaceMemberMapper;
import com.backend.devflow.models.User;
import com.backend.devflow.models.Workspace;
import com.backend.devflow.models.WorkspaceMember;
import com.backend.devflow.models.WorkspaceRole;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.repository.WorkspaceRepository;
import com.backend.devflow.request.UpdateWorkspaceMemberRequest;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class WorkspaceMemberService {
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceRepository workspaceRepository;
    private final UserRepository userRepository;
    private final WorkspaceMemberMapper workspaceMemberMapper;
    private final WorkspaceAccessPolicy workspaceAccessPolicy;
    private final IssueService issueService;

    public WorkspaceMemberService(WorkspaceMemberRepository workspaceMemberRepository,
                                  WorkspaceRepository workspaceRepository,
                                  UserRepository userRepository,
                                  WorkspaceMemberMapper workspaceMemberMapper,
                                  WorkspaceAccessPolicy workspaceAccessPolicy,
                                  IssueService issueService) {
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
        this.workspaceMemberMapper = workspaceMemberMapper;
        this.workspaceAccessPolicy = workspaceAccessPolicy;
        this.issueService = issueService;
    }

    public List<WorkspaceMemberDto> getMembers(UUID workspaceId, UserDetails currentUser) {
        workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId)
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));

        List<WorkspaceMember> members = workspaceMemberRepository.findByWorkspaceId(workspace.getId());

        return members.stream().map(this.workspaceMemberMapper::toDto).toList();
    }


    @Transactional
    public WorkspaceMemberDto updateMemberRole(UUID workspaceId, UUID targetUserPublicId, User actor, UpdateWorkspaceMemberRequest request) {
        User targetUser = userRepository.findByPublicId(targetUserPublicId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("User not found", null));
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));

        WorkspaceMember actorMember = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), actor.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("actor member not found", null));
            
            
        WorkspaceMember targetMember = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), targetUser.getId())
        .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("target member not found", null));
        
        validateRoleUpdate(actorMember, targetMember, request.getRoleName());
        applyRoleUpdate(targetMember, request.getRoleName());
        workspaceMemberRepository.save(targetMember);

        return workspaceMemberMapper.toDto(targetMember);
    }

    private void applyRoleUpdate(WorkspaceMember targetMember, @NotNull WorkspaceRole roleName) {
        targetMember.setRoleName(roleName);
    }

    private void validateRoleUpdate(WorkspaceMember actorMember, WorkspaceMember targetMember, @NotNull WorkspaceRole roleName) {
        // only OWNER can change roles
        if (actorMember.getRoleName() != WorkspaceRole.OWNER) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Only workspace owner can change role", null);
        }

        // Cannot change OWNER's role here
        if (targetMember.getRoleName() == WorkspaceRole.OWNER) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Cannot change the owner role", null);
        }

        // OWNER role has separate operation
        if (roleName == WorkspaceRole.OWNER) {
            ExceptionHelper.FORBIDDEN.throwCustomException("User transfer ownership instead", null);
        }
    }

    @Transactional
    public void removeMember(UUID workspaceId, UUID targetUserPublicId, User currentUser) {
        User targetUser = userRepository.findByPublicId(targetUserPublicId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("User not found", null));
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
        WorkspaceMember actorMember = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), currentUser.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("actor member not found", null));
        WorkspaceMember targetMember = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), targetUser.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("target member not found", null));
        validateRemoveMember(actorMember, targetMember);
        removeMemberData(targetMember);
    }

    private void validateRemoveMember(WorkspaceMember actorMember, WorkspaceMember targetMember) {
        WorkspaceRole actorRole = actorMember.getRoleName();
        WorkspaceRole targetRole = targetMember.getRoleName();
        // MEMBER cannot remove anyone
        if (actorRole == WorkspaceRole.MEMBER) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Only workspace owner or admin can remove members", null);
        }
        // Cannot remove workspace owner
        if (targetRole == WorkspaceRole.OWNER) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Cannot remove the workspace owner", null);
        }

        // ADMIN cannot remove another ADMIN
        if (actorRole == WorkspaceRole.ADMIN &&
            targetRole == WorkspaceRole.ADMIN) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Only workspace owner can remove an admin", null);
        }

        // Cannot use this endpoint to remove yourself
        if (actorMember.getId().equals(targetMember.getId())) {
            ExceptionHelper.FORBIDDEN.throwCustomException("Use leave workspace instead", null);
        }
    }

    private void removeMemberData(WorkspaceMember targetMember) {
        issueService.unassignInWorkspace(targetMember.getWorkspace().getId(), targetMember.getUser().getId());
        workspaceMemberRepository.delete(targetMember);
    }
}

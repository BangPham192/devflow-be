package com.backend.devflow.services;

import com.backend.devflow.exception.ExceptionHelper;
import com.backend.devflow.models.User;
import com.backend.devflow.models.Workspace;
import com.backend.devflow.models.WorkspaceMember;
import com.backend.devflow.models.WorkspaceRole;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.repository.WorkspaceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class WorkspaceAccessPolicy {
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;

    @Autowired
    public WorkspaceAccessPolicy(UserRepository userRepository, WorkspaceRepository workspaceRepository, WorkspaceMemberRepository workspaceMemberRepository) {
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    public WorkspaceMember require(UUID workspaceId, UserDetails currentUser, List<WorkspaceRole> rolesAllowed) {
        User user = userRepository.findByEmail(currentUser.getUsername());
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId)
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
        WorkspaceMember member = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), user.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Member not found", null));
        if (!rolesAllowed.isEmpty() && !rolesAllowed.contains(member.getRoleName())) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Insufficient role", null);
        }
        return member;
    }
}

package com.backend.devflow.controllers;

import com.backend.devflow.dtos.WorkspaceDto;
import com.backend.devflow.dtos.WorkspaceInvitationDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.interfaces.IWorkspaceController;
import com.backend.devflow.request.AcceptInvitationRequest;
import com.backend.devflow.request.InvitationCreateRequest;
import com.backend.devflow.request.WorkspaceCreateRequest;
import com.backend.devflow.request.WorkspaceUpdateRequest;
import com.backend.devflow.services.WorkspaceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class WorkspaceController extends BaseController implements IWorkspaceController {

    private final WorkspaceService workspaceService;

    @Autowired
    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @Override
    public Page<WorkspaceDto> getAllWorkspaces(PageRequestCustom pageRequest) {
        UserDetails currentUser = getCurrentUser();
        return workspaceService.getAllWorkspaces(pageRequest, currentUser);
    }

    @Override
    public WorkspaceDto createWorkspace(WorkspaceCreateRequest request) {
        UserDetails currentUser = getCurrentUser();
        return workspaceService.createWorkspace(request, currentUser);
    }

    @Override
    public WorkspaceDto getWorkspace(UUID id) {
        return workspaceService.getWorkspaceByPublicId(id, getCurrentUser());
    }

    @Override
    public WorkspaceDto updateWorkspace(UUID id, WorkspaceUpdateRequest request) {
        UserDetails currentUser = getCurrentUser();
        return workspaceService.updateWorkspace(id, currentUser, request);
    }

    @Override
    public void deleteWorkspace(UUID workspaceId) {
        workspaceService.deleteWorkspace(workspaceId, getCurrentUser());
    }

    @Override
    public ResponseEntity<Void> leaveWorkspace(UUID workspaceId) {
        UserDetails currentUser = getCurrentUser();
        workspaceService.leaveWorkspace(workspaceId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @Override
    public WorkspaceInvitationDto createInvitation(UUID workspaceId, InvitationCreateRequest request) {
        UserDetails currentUser = getCurrentUser();
        return workspaceService.createInvitation(workspaceId, request, currentUser);
    }

    @Override
    public Page<WorkspaceInvitationDto> getInvitations(UUID workspaceId, PageRequestCustom pageRequest) {
        return workspaceService.getInvitations(workspaceId, pageRequest, getCurrentUser());
    }

    @Override
    public ResponseEntity<Void> deleteInvitation(UUID workspaceId, UUID id) {
        return workspaceService.deleteInvitation(workspaceId, id, getCurrentUser());
    }

    @Override
    public WorkspaceInvitationDto acceptInvitation(AcceptInvitationRequest request) {
        return workspaceService.acceptInvitation(request, getCurrentUser());
    }
}

package com.backend.devflow.interfaces;

import com.backend.devflow.dtos.WorkspaceDto;
import com.backend.devflow.dtos.WorkspaceInvitationDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.request.AcceptInvitationRequest;
import com.backend.devflow.request.InvitationCreateRequest;
import com.backend.devflow.request.WorkspaceCreateRequest;
import com.backend.devflow.request.WorkspaceUpdateRequest;
import jakarta.validation.Valid;
import org.aspectj.weaver.loadtime.Options;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces")
public interface IWorkspaceController {

    @GetMapping("/getAll")
    Page<WorkspaceDto> getAllWorkspaces(PageRequestCustom pageRequest);

    @PostMapping
    WorkspaceDto createWorkspace(@RequestBody @Valid WorkspaceCreateRequest workspace);

    @GetMapping("/{workspaceId}")
    WorkspaceDto getWorkspace(@PathVariable("workspaceId") UUID workspaceId);

    @PatchMapping("/{workspaceId}")
    WorkspaceDto updateWorkspace(@PathVariable("workspaceId") UUID workspaceId, @RequestBody @Valid WorkspaceUpdateRequest workspace);

    @DeleteMapping("/{workspaceId}")
    void deleteWorkspace(@PathVariable("workspaceId") UUID workspaceId);

    @PostMapping("{workspaceId}/leave")
    ResponseEntity<Void> leaveWorkspace(@PathVariable("workspaceId") UUID workspaceId);

    @PostMapping("{workspaceId}/invitation")
    WorkspaceInvitationDto createInvitation(@PathVariable("workspaceId") UUID workspaceId, @RequestBody @Valid InvitationCreateRequest request);

    @GetMapping("{workspaceId}/invitations")
    Page<WorkspaceInvitationDto> getInvitations(@PathVariable("workspaceId") UUID workspaceId, PageRequestCustom pageRequest);

    @DeleteMapping("{workspaceId}/invitation/{id}")
    ResponseEntity<Void> deleteInvitation(@PathVariable("workspaceId") UUID workspaceId, @PathVariable("id") UUID id);

    @PostMapping("invitations/accept")
    WorkspaceInvitationDto acceptInvitation(@RequestBody @Valid AcceptInvitationRequest request);


}

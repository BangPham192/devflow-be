package com.backend.devflow.controllers;

import com.backend.devflow.dtos.IssueDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.interfaces.IIssueController;
import com.backend.devflow.models.IssueStatus;
import com.backend.devflow.request.IssueAssigneeRequest;
import com.backend.devflow.request.IssueCreateRequest;
import com.backend.devflow.request.IssueStatusRequest;
import com.backend.devflow.request.IssueUpdateRequest;
import com.backend.devflow.services.IssueService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class IssueController extends BaseController implements IIssueController {

    private final IssueService issueService;

    public IssueController(IssueService issueService) {
        this.issueService = issueService;
    }

    @Override
    public IssueDto createIssue(UUID workspaceId, UUID projectId, IssueCreateRequest request) {
        return issueService.createIssue(workspaceId, projectId, request, getCurrentUser());
    }

    @Override
    public Page<IssueDto> getIssues(UUID workspaceId, UUID projectId, IssueStatus status, UUID assigneeId,
                                    PageRequestCustom pageRequest) {
        return issueService.listIssues(workspaceId, projectId, status, assigneeId, pageRequest, getCurrentUser());
    }

    @Override
    public IssueDto getIssue(UUID workspaceId, UUID projectId, UUID issueId) {
        return issueService.getIssue(workspaceId, projectId, issueId, getCurrentUser());
    }

    @Override
    public IssueDto updateIssue(UUID workspaceId, UUID projectId, UUID issueId, IssueUpdateRequest request) {
        return issueService.updateIssue(workspaceId, projectId, issueId, request, getCurrentUser());
    }

    @Override
    public IssueDto changeStatus(UUID workspaceId, UUID projectId, UUID issueId, IssueStatusRequest request) {
        return issueService.changeStatus(workspaceId, projectId, issueId, request, getCurrentUser());
    }

    @Override
    public IssueDto assign(UUID workspaceId, UUID projectId, UUID issueId, IssueAssigneeRequest request) {
        return issueService.assign(workspaceId, projectId, issueId, request, getCurrentUser());
    }

    @Override
    public void deleteIssue(UUID workspaceId, UUID projectId, UUID issueId) {
        issueService.deleteIssue(workspaceId, projectId, issueId, getCurrentUser());
    }
}

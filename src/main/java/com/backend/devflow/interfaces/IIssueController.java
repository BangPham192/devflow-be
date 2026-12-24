package com.backend.devflow.interfaces;

import com.backend.devflow.dtos.IssueDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.models.IssueStatus;
import com.backend.devflow.request.IssueAssigneeRequest;
import com.backend.devflow.request.IssueCreateRequest;
import com.backend.devflow.request.IssueStatusRequest;
import com.backend.devflow.request.IssueUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/projects/{projectId}/issues")
public interface IIssueController {

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    IssueDto createIssue(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                         @Valid @RequestBody IssueCreateRequest request);

    @GetMapping
    Page<IssueDto> getIssues(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                             @RequestParam(name = "status", required = false) IssueStatus status,
                             @RequestParam(name = "assigneeId", required = false) UUID assigneeId,
                             PageRequestCustom pageRequest);

    @GetMapping("/{issueId}")
    IssueDto getIssue(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                      @PathVariable UUID issueId);

    @PatchMapping("/{issueId}")
    IssueDto updateIssue(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                         @PathVariable UUID issueId, @Valid @RequestBody IssueUpdateRequest request);

    @PutMapping("/{issueId}/status")
    IssueDto changeStatus(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                          @PathVariable UUID issueId, @Valid @RequestBody IssueStatusRequest request);

    @PutMapping("/{issueId}/assignee")
    IssueDto assign(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                    @PathVariable UUID issueId, @Valid @RequestBody IssueAssigneeRequest request);

    @DeleteMapping("/{issueId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteIssue(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                     @PathVariable UUID issueId);
}

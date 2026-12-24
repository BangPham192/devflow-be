package com.backend.devflow.interfaces;

import com.backend.devflow.dtos.IssueCommentDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.request.IssueCommentRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/projects/{projectId}/issues/{issueId}/comments")
public interface IIssueCommentController {

    @GetMapping
    Page<IssueCommentDto> getComments(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                                      @PathVariable UUID issueId, PageRequestCustom pageRequest);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    IssueCommentDto addComment(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                               @PathVariable UUID issueId, @Valid @RequestBody IssueCommentRequest request);

    @PatchMapping("/{commentId}")
    IssueCommentDto updateComment(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                                  @PathVariable UUID issueId, @PathVariable UUID commentId,
                                  @Valid @RequestBody IssueCommentRequest request);

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteComment(@PathVariable UUID workspaceId, @PathVariable UUID projectId,
                       @PathVariable UUID issueId, @PathVariable UUID commentId);
}

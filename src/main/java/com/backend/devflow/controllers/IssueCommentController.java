package com.backend.devflow.controllers;

import com.backend.devflow.dtos.IssueCommentDto;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.interfaces.IIssueCommentController;
import com.backend.devflow.request.IssueCommentRequest;
import com.backend.devflow.services.IssueCommentService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class IssueCommentController extends BaseController implements IIssueCommentController {

    private final IssueCommentService commentService;

    public IssueCommentController(IssueCommentService commentService) {
        this.commentService = commentService;
    }

    @Override
    public Page<IssueCommentDto> getComments(UUID workspaceId, UUID projectId, UUID issueId,
                                             PageRequestCustom pageRequest) {
        return commentService.listComments(workspaceId, projectId, issueId, pageRequest, getCurrentUser());
    }

    @Override
    public IssueCommentDto addComment(UUID workspaceId, UUID projectId, UUID issueId, IssueCommentRequest request) {
        return commentService.addComment(workspaceId, projectId, issueId, request, getCurrentUser());
    }

    @Override
    public IssueCommentDto updateComment(UUID workspaceId, UUID projectId, UUID issueId, UUID commentId,
                                         IssueCommentRequest request) {
        return commentService.updateComment(workspaceId, projectId, issueId, commentId, request, getCurrentUser());
    }

    @Override
    public void deleteComment(UUID workspaceId, UUID projectId, UUID issueId, UUID commentId) {
        commentService.deleteComment(workspaceId, projectId, issueId, commentId, getCurrentUser());
    }
}

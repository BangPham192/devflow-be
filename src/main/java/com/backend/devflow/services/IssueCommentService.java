package com.backend.devflow.services;

import com.backend.devflow.dtos.IssueCommentDto;
import com.backend.devflow.exception.ExceptionHelper;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.mapper.IssueCommentMapper;
import com.backend.devflow.models.IssueComment;
import com.backend.devflow.models.WorkspaceMember;
import com.backend.devflow.models.WorkspaceRole;
import com.backend.devflow.repository.IssueCommentRepository;
import com.backend.devflow.request.IssueCommentRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/** Access to a comment always goes through its issue, checked by {@link IssueService}. */
@Service
public class IssueCommentService {

    private static final int MAX_PAGE_SIZE = 100;

    private final IssueService issueService;
    private final IssueCommentRepository commentRepository;
    private final IssueCommentMapper commentMapper;

    public IssueCommentService(IssueService issueService,
                               IssueCommentRepository commentRepository,
                               IssueCommentMapper commentMapper) {
        this.issueService = issueService;
        this.commentRepository = commentRepository;
        this.commentMapper = commentMapper;
    }

    @Transactional(readOnly = true)
    public Page<IssueCommentDto> listComments(UUID workspaceId, UUID projectId, UUID issueId,
                                              PageRequestCustom pageRequest, UserDetails currentUser) {
        IssueService.IssueAccess access = issueService.requireReadAccess(workspaceId, projectId, issueId, currentUser);
        PageRequest page = PageRequest.of(
                Math.max(pageRequest.getPage(), 0),
                Math.min(Math.max(pageRequest.getPageSize(), 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return commentRepository.findAllByIssueIdAndDeletedAtIsNull(access.issue().getId(), page)
                .map(commentMapper::toDto);
    }

    @Transactional
    public IssueCommentDto addComment(UUID workspaceId, UUID projectId, UUID issueId,
                                      IssueCommentRequest request, UserDetails currentUser) {
        IssueService.IssueAccess access = issueService.requireWriteAccess(workspaceId, projectId, issueId, currentUser);

        IssueComment comment = commentMapper.toEntity(request, access.issue().getId(), access.member().getUser());
        return commentMapper.toDto(commentRepository.save(comment));
    }

    @Transactional
    public IssueCommentDto updateComment(UUID workspaceId, UUID projectId, UUID issueId, UUID commentId,
                                         IssueCommentRequest request, UserDetails currentUser) {
        IssueService.IssueAccess access = issueService.requireWriteAccess(workspaceId, projectId, issueId, currentUser);
        IssueComment comment = requireComment(commentId, access);
        if (!isAuthor(comment, access.member())) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Only the author can edit a comment", null);
        }
        comment.setBody(request.getBody().trim());
        // Flush so the returned updatedAt is the stored one.
        return commentMapper.toDto(commentRepository.saveAndFlush(comment));
    }

    @Transactional
    public void deleteComment(UUID workspaceId, UUID projectId, UUID issueId, UUID commentId,
                              UserDetails currentUser) {
        IssueService.IssueAccess access = issueService.requireWriteAccess(workspaceId, projectId, issueId, currentUser);
        IssueComment comment = requireComment(commentId, access);
        if (access.member().getRoleName() == WorkspaceRole.MEMBER && !isAuthor(comment, access.member())) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Members can delete only their own comments", null);
        }
        comment.setDeletedAt(LocalDateTime.now());
        commentRepository.save(comment);
    }

    private IssueComment requireComment(UUID commentId, IssueService.IssueAccess access) {
        return commentRepository.findByPublicIdAndIssueIdAndDeletedAtIsNull(commentId, access.issue().getId())
                .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Comment not found", null));
    }

    private boolean isAuthor(IssueComment comment, WorkspaceMember member) {
        return comment.getAuthor().getId().equals(member.getUser().getId());
    }
}

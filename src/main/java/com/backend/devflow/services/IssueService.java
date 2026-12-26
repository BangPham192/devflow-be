package com.backend.devflow.services;

import com.backend.devflow.dtos.IssueDto;
import com.backend.devflow.exception.ExceptionHelper;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.mapper.IssueMapper;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.IssueRepository;
import com.backend.devflow.repository.ProjectRepository;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.request.IssueAssigneeRequest;
import com.backend.devflow.request.IssueCreateRequest;
import com.backend.devflow.request.IssueStatusRequest;
import com.backend.devflow.request.IssueUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class IssueService {

    private static final Set<WorkspaceRole> WRITE_ROLES =
            EnumSet.of(WorkspaceRole.OWNER, WorkspaceRole.ADMIN, WorkspaceRole.MEMBER);
    private static final int MAX_PAGE_SIZE = 100;

    private final IssueRepository issueRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceAccessPolicy workspaceAccessPolicy;
    private final IssueMapper issueMapper;
    private final UserRepository userRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;

    public IssueService(IssueRepository issueRepository,
                        ProjectRepository projectRepository,
                        WorkspaceAccessPolicy workspaceAccessPolicy,
                        IssueMapper issueMapper,
                        UserRepository userRepository,
                        WorkspaceMemberRepository workspaceMemberRepository) {
        this.issueRepository = issueRepository;
        this.projectRepository = projectRepository;
        this.workspaceAccessPolicy = workspaceAccessPolicy;
        this.issueMapper = issueMapper;
        this.userRepository = userRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    @Transactional
    public IssueDto createIssue(UUID workspaceId, UUID projectId, IssueCreateRequest request,
                                UserDetails currentUser) {
        WorkspaceMember member = requireWriter(workspaceId, currentUser);
        Project project = requireActiveProject(projectId, member);

        Issue issue = issueMapper.toEntity(request);
        issue.setTitle(issue.getTitle().trim());
        issue.setProjectId(project.getId());
        issue.setStatus(IssueStatus.TODO);
        issue.setReporter(member.getUser());
        return issueMapper.toDto(issueRepository.save(issue));
    }

    @Transactional(readOnly = true)
    public Page<IssueDto> listIssues(UUID workspaceId, UUID projectId, IssueStatus status, UUID assigneeId,
                                     PageRequestCustom pageRequest, UserDetails currentUser) {
        WorkspaceMember member = workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        Project project = requireProject(projectId, member);

        PageRequest page = PageRequest.of(
                Math.max(pageRequest.getPage(), 0),
                Math.min(Math.max(pageRequest.getPageSize(), 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return findIssues(project.getId(), status, assigneeId, page).map(issueMapper::toDto);
    }

    private Page<Issue> findIssues(Long projectId, IssueStatus status, UUID assigneeId, Pageable page) {
        if (status != null && assigneeId != null) {
            return issueRepository.findAllByProjectIdAndStatusAndAssigneePublicIdAndDeletedAtIsNull(
                    projectId, status, assigneeId, page);
        }
        if (status != null) {
            return issueRepository.findAllByProjectIdAndStatusAndDeletedAtIsNull(projectId, status, page);
        }
        if (assigneeId != null) {
            return issueRepository.findAllByProjectIdAndAssigneePublicIdAndDeletedAtIsNull(projectId, assigneeId, page);
        }
        return issueRepository.findAllByProjectIdAndDeletedAtIsNull(projectId, page);
    }

    /** Called when a user stops being a member: their issues in the workspace become unassigned. */
    @Transactional
    public void unassignInWorkspace(Long workspaceId, Long userId) {
        List<Long> projectIds = projectRepository.findAllByWorkspaceId(workspaceId).stream()
                .map(Project::getId)
                .toList();
        if (projectIds.isEmpty()) {
            return;
        }
        // Dirty checking bumps @Version, so a stale edit of these issues is rejected.
        issueRepository.findAllByAssigneeIdAndProjectIdIn(userId, projectIds)
                .forEach(issue -> issue.setAssignee(null));
    }

    @Transactional(readOnly = true)
    public IssueDto getIssue(UUID workspaceId, UUID projectId, UUID issueId, UserDetails currentUser) {
        WorkspaceMember member = workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        Project project = requireProject(projectId, member);
        return issueMapper.toDto(requireIssue(issueId, project));
    }

    @Transactional
    public IssueDto updateIssue(UUID workspaceId, UUID projectId, UUID issueId, IssueUpdateRequest request,
                                UserDetails currentUser) {
        Issue issue = requireEditableIssue(projectId, issueId, requireWriter(workspaceId, currentUser));
        if (!request.getVersion().equals(issue.getVersion())) {
            throw ExceptionHelper.CONFLICT.throwCustomException("Issue was changed by someone else", null);
        }
        issueMapper.update(issue, request);
        issue.setTitle(issue.getTitle().trim());
        return save(issue);
    }

    @Transactional
    public IssueDto changeStatus(UUID workspaceId, UUID projectId, UUID issueId, IssueStatusRequest request,
                                 UserDetails currentUser) {
        Issue issue = requireEditableIssue(projectId, issueId, requireWriter(workspaceId, currentUser));
        issue.setStatus(request.getStatus());
        if (IssueStatus.DONE == request.getStatus()) {
            if (issue.getDoneAt() == null) {
                issue.setDoneAt(LocalDateTime.now());
            }
        } else {
            issue.setDoneAt(null);
        }
        return save(issue);
    }

    @Transactional
    public IssueDto assign(UUID workspaceId, UUID projectId, UUID issueId, IssueAssigneeRequest request,
                           UserDetails currentUser) {
        WorkspaceMember member = requireWriter(workspaceId, currentUser);
        Issue issue = requireEditableIssue(projectId, issueId, member);
        issue.setAssignee(request.getUserId() == null ? null : requireMember(request.getUserId(), member));
        return save(issue);
    }

    @Transactional
    public void deleteIssue(UUID workspaceId, UUID projectId, UUID issueId, UserDetails currentUser) {
        WorkspaceMember member = requireWriter(workspaceId, currentUser);
        Issue issue = requireEditableIssue(projectId, issueId, member);
        if (member.getRoleName() == WorkspaceRole.MEMBER
                && !issue.getReporter().getId().equals(member.getUser().getId())) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Members can delete only their own issues", null);
        }
        issue.setDeletedAt(LocalDateTime.now());
        issueRepository.save(issue);
    }

    /** The caller's membership and an issue they may act on. */
    record IssueAccess(WorkspaceMember member, Issue issue) {
    }

    /** For the issue's sub-resources: any member may read, also in an archived project. */
    IssueAccess requireReadAccess(UUID workspaceId, UUID projectId, UUID issueId, UserDetails currentUser) {
        WorkspaceMember member = workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        return new IssueAccess(member, requireIssue(issueId, requireProject(projectId, member)));
    }

    /** For the issue's sub-resources: not a viewer, and the project is not archived. */
    IssueAccess requireWriteAccess(UUID workspaceId, UUID projectId, UUID issueId, UserDetails currentUser) {
        WorkspaceMember member = requireWriter(workspaceId, currentUser);
        return new IssueAccess(member, requireEditableIssue(projectId, issueId, member));
    }

    /** Flushes so the returned version and updatedAt are the stored ones. */
    private IssueDto save(Issue issue) {
        return issueMapper.toDto(issueRepository.saveAndFlush(issue));
    }

    private WorkspaceMember requireWriter(UUID workspaceId, UserDetails currentUser) {
        WorkspaceMember member = workspaceAccessPolicy.require(workspaceId, currentUser, List.of());
        if (!WRITE_ROLES.contains(member.getRoleName())) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Viewers cannot change issues", null);
        }
        return member;
    }

    private Project requireActiveProject(UUID projectId, WorkspaceMember member) {
        Project project = requireProject(projectId, member);
        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw ExceptionHelper.CONFLICT.throwCustomException("Project is archived", null);
        }
        return project;
    }

    private Issue requireEditableIssue(UUID projectId, UUID issueId, WorkspaceMember member) {
        return requireIssue(issueId, requireActiveProject(projectId, member));
    }

    private Issue requireIssue(UUID issueId, Project project) {
        return issueRepository.findByPublicIdAndProjectIdAndDeletedAtIsNull(issueId, project.getId())
                .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Issue not found", null));
    }

    private User requireMember(UUID userId, WorkspaceMember actor) {
        return userRepository.findByPublicId(userId)
                .filter(user -> workspaceMemberRepository
                        .findByWorkspaceIdAndUserId(actor.getWorkspace().getId(), user.getId())
                        .isPresent())
                .orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException(
                        "Assignee must be a member of the workspace", null));
    }

    /** A project of another workspace is reported as missing, so its existence does not leak. */
    private Project requireProject(UUID projectId, WorkspaceMember member) {
        return projectRepository.findByPublicId(projectId)
                .filter(project -> project.getWorkspaceId().equals(member.getWorkspace().getId()))
                .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Project not found", null));
    }
}

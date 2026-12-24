package com.backend.devflow.services;

import com.backend.devflow.ConfigReader;
import com.backend.devflow.dtos.WorkspaceDto;
import com.backend.devflow.dtos.WorkspaceInvitationDto;
import com.backend.devflow.exception.ExceptionHelper;
import com.backend.devflow.http.PageRequestCustom;
import com.backend.devflow.mapper.WorkspaceMapper;
import com.backend.devflow.models.*;
import com.backend.devflow.repository.UserRepository;
import com.backend.devflow.repository.WorkspaceInvitationRepository;
import com.backend.devflow.repository.WorkspaceMemberRepository;
import com.backend.devflow.repository.WorkspaceRepository;
import com.backend.devflow.request.AcceptInvitationRequest;
import com.backend.devflow.request.InvitationCreateRequest;
import com.backend.devflow.request.WorkspaceCreateRequest;
import com.backend.devflow.request.WorkspaceUpdateRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class WorkspaceService {
    private static final Logger LOG = LoggerFactory.getLogger(WorkspaceService.class);
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final UserRepository userRepository;
    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceAccessPolicy workspaceAccessPolicy;
    private final ConfigReader configReader;
    private final IssueService issueService;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int INVITATION_TTL_DAYS = 7;

    @Autowired
    public WorkspaceService(WorkspaceRepository workspaceRepository,
                            WorkspaceMemberRepository workspaceMemberRepository,
                            UserRepository userRepository,
                            WorkspaceMapper workspaceMapper,
                            WorkspaceInvitationRepository invitationRepository,
                            WorkspaceAccessPolicy workspaceAccessPolicy,
                            ConfigReader configReader,
                            IssueService issueService) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.userRepository = userRepository;
        this.workspaceMapper = workspaceMapper;
        this.invitationRepository = invitationRepository;
        this.workspaceAccessPolicy = workspaceAccessPolicy;
        this.configReader = configReader;
        this.issueService = issueService;
    }

    public Page<WorkspaceDto> getAllWorkspaces(PageRequestCustom pageRequest, UserDetails currentUser) {
        PageRequest page = PageRequest.of(pageRequest.getPage(), pageRequest.getPageSize(), Sort.by(Sort.Direction.ASC, "createdAt"));

        Page<Workspace> workspacesPage = workspaceRepository.findAllByMemberEmail(currentUser.getUsername(), page);
        if (workspacesPage.getTotalElements() == 0) {
            return new PageImpl<>(new ArrayList<>());
        }
        List<WorkspaceDto> workspaceDtos = workspacesPage.getContent().stream()
            .map(this.workspaceMapper::toDto).toList();
        return new  PageImpl<>(workspaceDtos, page, workspacesPage.getTotalElements());
    }

    @Transactional
    public WorkspaceDto createWorkspace(WorkspaceCreateRequest request, UserDetails currentUser) {
        User user = userRepository.findByEmail(currentUser.getUsername());
        if (user == null) {
            ExceptionHelper.BAD_REQUEST.throwCustomException("User not found", null);
        }
        // create workspace
        Workspace workspace = this.workspaceMapper.toEntity(request);
        workspace.setOwner(user);
        workspace.setStatus(WorkspaceStatus.OPEN);
        workspaceRepository.save(workspace);

        //create workspace membership
        WorkspaceMember member = new WorkspaceMember();
        member.setUser(user);
        member.setWorkspace(workspace);
        member.setRoleName(WorkspaceRole.OWNER);
        workspaceMemberRepository.save(member);
        return this.workspaceMapper.toDto(workspace);
    }

    public WorkspaceDto getWorkspaceByPublicId(UUID id, UserDetails currentUser) {
        workspaceAccessPolicy.require(id, currentUser, List.of());
        Workspace workspace = workspaceRepository.findByPublicId(id).orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException("Workspace not found", null));
        return this.workspaceMapper.toDto(workspace);
    }


    public WorkspaceDto updateWorkspace(UUID id, UserDetails currentUser, WorkspaceUpdateRequest request) {
        workspaceAccessPolicy.require(id, currentUser, List.of(WorkspaceRole.OWNER, WorkspaceRole.ADMIN));
        User user = userRepository.findByEmail(currentUser.getUsername());
        if (user == null) {
            ExceptionHelper.BAD_REQUEST.throwCustomException("User not found", null);
        }

        Workspace workspace = workspaceRepository.findByPublicId(id).orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException("Workspace not found", null));
        workspace = this.workspaceMapper.update(workspace, request);
        workspaceRepository.save(workspace);

        return this.workspaceMapper.toDto(workspace);

    }

    public void deleteWorkspace(UUID workspaceId, UserDetails currentUser) {
        workspaceAccessPolicy.require(workspaceId, currentUser, List.of(WorkspaceRole.OWNER));
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException("Workspace not found", null));
        workspaceRepository.delete(workspace);
    }

    @Transactional
    public void leaveWorkspace(UUID workspaceId, UserDetails currentUser) {
        User actor = userRepository.findByEmail(currentUser.getUsername());
        if (actor == null) {
            ExceptionHelper.BAD_REQUEST.throwCustomException("User not found", null);
        }
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException("Workspace not found", null));
        WorkspaceMember actorMember = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), actor.getId()).orElseThrow(() -> ExceptionHelper.BAD_REQUEST.throwCustomException("User not found", null   ));
        if (WorkspaceRole.OWNER.equals(actorMember.getRoleName())) {
            ExceptionHelper.BAD_REQUEST.throwCustomException("Workspace owner cannot leave the workspace. " +
                "Transfer ownership first.", null);
        }
        issueService.unassignInWorkspace(workspace.getId(), actor.getId());
        workspaceMemberRepository.delete(actorMember);
    }

    @Transactional
    public WorkspaceInvitationDto createInvitation(UUID workspaceId, InvitationCreateRequest request, UserDetails currentUser) {
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
        User inviter = userRepository.findByEmail(currentUser.getUsername());
        if (inviter == null) {
            ExceptionHelper.NOT_FOUND.throwCustomException("User not found", null);
        }
        WorkspaceMember actor = workspaceMemberRepository
            .findByWorkspaceIdAndUserId(workspace.getId(), inviter.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
            
        // validate
        validateInvitePermission(actor.getRoleName(), request.getRoleName());
        String email = request.getEmail().trim().toLowerCase();
        ensureCanBeInvited(workspace, email);

        // create invitation
        String token = generateToken();
        WorkspaceInvitation invitation = workspaceMapper.toEntity(request);
        invitation.setEmail(email);
        invitation.setInviter(inviter);
        invitation.setWorkspace(workspace);
        invitation.setExpiresAt(LocalDateTime.now().plusDays(INVITATION_TTL_DAYS));
        invitation.setStatus(WorkspaceInvitationStatus.PENDING);
        invitation.setTokenHash(hashToken(token));
        invitationRepository.save(invitation);
        logInvitationLink(invitation, token);
        return workspaceMapper.toDto(invitation);
    }

    /**
     * Local-development stand-in for e-mail delivery. The link carries the raw token, so
     * {@code app.invitation.log-link} must stay off wherever logs are shared.
     * The token is in the URL fragment, which browsers do not send to the web server.
     */
    private void logInvitationLink(WorkspaceInvitation invitation, String token) {
        if (configReader.isLogInvitationLink()) {
            LOG.info("Invitation link for {}: {}/invitations/accept#token={}",
                invitation.getEmail(), configReader.getFrontendUrl(), token);
        }
    }

    private void ensureCanBeInvited(Workspace workspace, String email) {
        User invitee = userRepository.findByEmail(email);
        if (invitee != null && workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), invitee.getId()).isPresent()) {
            throw ExceptionHelper.BAD_REQUEST.throwCustomException("User is already a member", null);
        }

        if (invitationRepository.existsByWorkspaceIdAndEmailAndStatusAndExpiresAtAfter(
            workspace.getId(), email, WorkspaceInvitationStatus.PENDING, LocalDateTime.now())) {
            throw ExceptionHelper.BAD_REQUEST.throwCustomException("A pending invitation already exists", null);
        }
    }

    private void validateInvitePermission(WorkspaceRole actorRole, WorkspaceRole inviteRole) {
        if (actorRole != WorkspaceRole.OWNER && actorRole != WorkspaceRole.ADMIN) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Only owner or admin can invite", null);
        }

        if (inviteRole == WorkspaceRole.OWNER) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Cannot invite as owner", null);
        }

        if (actorRole == WorkspaceRole.ADMIN && inviteRole == WorkspaceRole.ADMIN) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Only owner can invite an admin", null);
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw ExceptionHelper.BAD_REQUEST.throwCustomException("SHA-256 algorithm not found", null);
        }
    }

    public Page<WorkspaceInvitationDto> getInvitations(UUID workspaceId, PageRequestCustom pageRequest, UserDetails currentUser) {
        User inviter = userRepository.findByEmail(currentUser.getUsername());
        if (inviter == null) {
            ExceptionHelper.NOT_FOUND.throwCustomException("User not found", null);
        }
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
        WorkspaceMember actor = workspaceMemberRepository
            .findByWorkspaceIdAndUserId(workspace.getId(), inviter.getId())
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));

        if (actor.getRoleName() != WorkspaceRole.OWNER &&  actor.getRoleName() != WorkspaceRole.ADMIN) {
            throw ExceptionHelper.FORBIDDEN.throwCustomException("Only owner or admin can see pending invite", null);
        }

        PageRequest page = PageRequest.of(pageRequest.getPage(), pageRequest.getPageSize(), Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<WorkspaceInvitation> invitationPage = invitationRepository
            .findByWorkspaceIdAndStatusAndExpiresAtAfter(workspace.getId(), WorkspaceInvitationStatus.PENDING, LocalDateTime.now(), page);
        if (invitationPage.getTotalElements() == 0) {
            return new PageImpl<>(new ArrayList<>());
        }
        List<WorkspaceInvitationDto> invitationDtos = invitationPage.getContent().stream()
            .map(invitation -> {
                WorkspaceInvitationDto invitationDto = workspaceMapper.toDto(invitation);
                return invitationDto;
            })
            .toList();
        return new PageImpl<>(invitationDtos, page, invitationPage.getTotalElements());
    }

    public ResponseEntity<Void> deleteInvitation(UUID workspaceId, UUID invitationId, UserDetails currentUser) {
        workspaceAccessPolicy.require(workspaceId, currentUser, List.of(WorkspaceRole.OWNER, WorkspaceRole.ADMIN));
        Workspace workspace = workspaceRepository.findByPublicId(workspaceId).orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace not found", null));
        WorkspaceInvitation workspaceInvitation = invitationRepository.findByWorkspaceIdAndPublicId(workspace.getId(), invitationId).orElseThrow(()
        -> ExceptionHelper.NOT_FOUND.throwCustomException("Workspace invitation not found", null));
        workspaceInvitation.setStatus(WorkspaceInvitationStatus.CANCELLED);
        invitationRepository.save(workspaceInvitation);
        return ResponseEntity.ok().build();

    }

    @Transactional
    public WorkspaceInvitationDto acceptInvitation(AcceptInvitationRequest request, UserDetails currentUser) {
        User user = userRepository.findByEmail(currentUser.getUsername());
        if (user == null) {
            throw ExceptionHelper.UNAUTHORIZED.throwCustomException("User not found", null);
        }
        WorkspaceInvitation invitation = invitationRepository.findByTokenHash(hashToken(request.getToken()))
            .orElseThrow(() -> ExceptionHelper.NOT_FOUND.throwCustomException("Invitation not found", null));

        if (!invitation.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw ExceptionHelper.NOT_FOUND.throwCustomException("Invitation not found", null);
        }

        if (invitation.getStatus() != WorkspaceInvitationStatus.PENDING) {
            throw ExceptionHelper.CONFLICT.throwCustomException("Invitation is no longer pending", null);
        }

        if (invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw ExceptionHelper.UNPROCESSABLE_ENTITY.throwCustomException("Invitation is expired", null);
        }

        Workspace workspace = invitation.getWorkspace();
        Optional<WorkspaceMember> memberOptional = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspace.getId(), user.getId());
        if (memberOptional.isPresent()) {
            throw ExceptionHelper.CONFLICT.throwCustomException("User is already a member", null);
        }

        WorkspaceMember member = new WorkspaceMember();
        member.setUser(user);
        member.setWorkspace(workspace);
        member.setRoleName(invitation.getRoleName());
        workspaceMemberRepository.save(member);

        invitation.setStatus(WorkspaceInvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(LocalDateTime.now());

        return workspaceMapper.toDto(invitationRepository.save(invitation));
    }
}

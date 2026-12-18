package com.vn.otech.group.service;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Category;
import com.vn.otech.entity.Group;
import com.vn.otech.entity.GroupJoinRequest;
import com.vn.otech.entity.GroupMember;
import com.vn.otech.entity.GroupMemberId;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.NotificationType;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.PostImage;
import com.vn.otech.entity.RoleName;
import com.vn.otech.entity.User;
import com.vn.otech.group.dto.GroupJoinRequestResponse;
import com.vn.otech.group.dto.GroupMemberResponse;
import com.vn.otech.group.dto.GroupPageResponse;
import com.vn.otech.group.dto.GroupRequest;
import com.vn.otech.group.dto.GroupResponse;
import com.vn.otech.group.repository.GroupJoinRequestRepository;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.group.repository.GroupProjection;
import com.vn.otech.group.repository.GroupRepository;
import com.vn.otech.market.repository.CategoryRepository;
import com.vn.otech.notification.service.NotificationService;
import com.vn.otech.post.dto.PostRequest;
import com.vn.otech.post.dto.PostResponse;
import com.vn.otech.post.repository.PostImageRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.post.service.PostService;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class GroupService {
    private static final int MAX_PAGE_SIZE = 48;

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final GroupJoinRequestRepository joinRequestRepository;
    private final PostRepository postRepository;
    private final PostImageRepository postImageRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final PostService postService;
    private final NotificationService notificationService;

    public GroupService(
            GroupRepository groupRepository,
            GroupMemberRepository memberRepository,
            GroupJoinRequestRepository joinRequestRepository,
            PostRepository postRepository,
            PostImageRepository postImageRepository,
            CategoryRepository categoryRepository,
            UserRepository userRepository,
            PostService postService,
            NotificationService notificationService) {
        this.groupRepository = groupRepository;
        this.memberRepository = memberRepository;
        this.joinRequestRepository = joinRequestRepository;
        this.postRepository = postRepository;
        this.postImageRepository = postImageRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.postService = postService;
        this.notificationService = notificationService;
    }

    public GroupPageResponse listGroups(String search, UUID categoryId, int page, int size) {
        validatePage(page, size);
        String normalizedSearch = search == null ? "" : search.trim();
        var result = groupRepository.findDiscoverableGroups(
                normalizedSearch, categoryId, PageRequest.of(page, size, Sort.unsorted()));
        return GroupPageResponse.from(result.map(this::toResponse));
    }

    public GroupPageResponse listOwnedGroups(String email, int page, int size) {
        validatePage(page, size);
        User owner = findActiveUser(email);
        var result = groupRepository.findOwnedGroups(
                owner.getId(), PageRequest.of(page, size, Sort.unsorted()));
        return GroupPageResponse.from(result.map(this::toResponse));
    }

    public GroupPageResponse listJoinedGroups(String email, int page, int size) {
        validatePage(page, size);
        User member = findActiveUser(email);
        var result = groupRepository.findJoinedGroups(
                member.getId(), PageRequest.of(page, size, Sort.unsorted()));
        return GroupPageResponse.from(result.map(group -> toResponse(group, true)));
    }

    public GroupResponse getGroup(UUID groupId, String email) {
        Group group = findGroup(groupId);
        User viewer = findOptionalActiveUser(email);
        GroupMember member = viewer == null ? null : memberRepository
                .findById_GroupIdAndId_UserId(groupId, viewer.getId()).orElse(null);
        if (group.isHidden()) {
            throw groupNotFound();
        }
        String requestStatus = viewer == null ? null : joinRequestRepository
                .findByGroup_IdAndUser_IdAndStatus(groupId, viewer.getId(), "PENDING")
                .map(GroupJoinRequest::getStatus)
                .orElse(null);
        return toResponse(
                group,
                ownerOf(group, viewer)
                        ? "OWNER"
                        : isGlobalModerator(viewer) ? "MODERATOR" : member == null ? null : member.getRole(),
                ownerOf(group, viewer) || member != null,
                requestStatus);
    }

    @Transactional
    public GroupResponse createGroup(String email, GroupRequest request) {
        User owner = findActiveUser(email);
        Group group = new Group();
        group.setOwner(owner);
        applyRequest(group, request, true);
        group = groupRepository.saveAndFlush(group);
        GroupMember ownerMembership = new GroupMember();
        ownerMembership.setId(new GroupMemberId(group.getId(), owner.getId()));
        ownerMembership.setGroup(group);
        ownerMembership.setUser(owner);
        ownerMembership.setRole("OWNER");
        memberRepository.save(ownerMembership);
        return toResponse(group, "OWNER", true, null);
    }

    @Transactional
    public GroupResponse updateGroup(String email, UUID groupId, GroupRequest request) {
        User user = findActiveUser(email);
        Group group = findGroup(groupId);
        if (!ownerOf(group, user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the group owner can update this group");
        }
        applyRequest(group, request, false);
        return toResponse(groupRepository.save(group), "OWNER", true, null);
    }

    @Transactional
    public void deleteGroup(String email, UUID groupId) {
        User user = findActiveUser(email);
        Group group = findGroup(groupId);
        if (!ownerOf(group, user) && !isAdministrator(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the group owner can delete this group");
        }
        joinRequestRepository.deleteByGroup_Id(groupId);
        postRepository.deleteByGroup_Id(groupId);
        groupRepository.delete(group);
    }

    @Transactional
    public String joinGroup(String email, UUID groupId) {
        User user = findActiveUser(email);
        Group group = requireVisibleGroup(groupId);
        if (ownerOf(group, user)) {
            return "JOINED";
        }
        if (memberRepository.existsById_GroupIdAndId_UserId(groupId, user.getId())) {
            return "JOINED";
        }
        if (group.getVisibility() == GroupVisibility.PUBLIC) {
            saveMembership(group, user, "MEMBER");
            return "JOINED";
        }
        if (!joinRequestRepository.existsByGroup_IdAndUser_IdAndStatus(groupId, user.getId(), "PENDING")) {
            GroupJoinRequest request = new GroupJoinRequest();
            request.setGroup(group);
            request.setUser(user);
            request.setStatus("PENDING");
            joinRequestRepository.save(request);
            notificationService.create(
                    group.getOwner(),
                    NotificationType.GROUP_JOIN_REQUEST,
                    "New join request",
                    user.getFullName() + " asked to join " + group.getName() + ".",
                    group.getId());
        }
        return "PENDING";
    }

    @Transactional
    public void leaveGroup(String email, UUID groupId) {
        User user = findActiveUser(email);
        Group group = findGroup(groupId);
        if (ownerOf(group, user)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The group owner cannot leave their own group");
        }
        memberRepository.findById_GroupIdAndId_UserId(groupId, user.getId())
                .ifPresent(memberRepository::delete);
        joinRequestRepository.findByGroup_IdAndUser_IdAndStatus(groupId, user.getId(), "PENDING")
                .ifPresent(joinRequestRepository::delete);
    }

    public List<GroupJoinRequestResponse> listJoinRequests(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        User viewer = findActiveUser(email);
        requireModerator(group, viewer);
        return joinRequestRepository.findByGroup_IdAndStatusOrderById(groupId, "PENDING").stream()
                .map(request -> new GroupJoinRequestResponse(
                        request.getId(),
                        request.getUser().getId(),
                        request.getUser().getFullName(),
                        request.getUser().getAvatarUrl(),
                        request.getStatus()))
                .toList();
    }

    @Transactional
    public void decideJoinRequest(String email, UUID groupId, UUID requestId, boolean approved) {
        Group group = requireVisibleGroup(groupId);
        User moderator = findActiveUser(email);
        requireModerator(group, moderator);
        GroupJoinRequest request = joinRequestRepository.findByIdAndGroup_Id(requestId, groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Join request not found"));
        if (!"PENDING".equals(request.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Join request has already been reviewed");
        }
        request.setStatus(approved ? "APPROVED" : "REJECTED");
        if (approved) {
            saveMembership(group, request.getUser(), "MEMBER");
            notificationService.create(
                    request.getUser(),
                    NotificationType.GROUP_JOIN_ACCEPTED,
                    "Join request accepted",
                    "Your request to join " + group.getName() + " was accepted.",
                    group.getId());
        }
    }

    @Transactional
    public void updateMemberRole(String email, UUID groupId, UUID memberId, String role) {
        Group group = requireVisibleGroup(groupId);
        User owner = findActiveUser(email);
        if (!ownerOf(group, owner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the group owner can manage moderators");
        }
        GroupMember member = memberRepository.findById_GroupIdAndId_UserId(groupId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group member not found"));
        if ("OWNER".equals(member.getRole()) || ownerOf(group, member.getUser())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The group owner role cannot be changed");
        }
        member.setRole(role);
    }

    public List<GroupMemberResponse> listMembers(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        requireModerator(group, findActiveUser(email));
        return memberRepository.findById_GroupIdOrderByUser_FullName(groupId).stream()
                .map(member -> new GroupMemberResponse(
                        member.getUser().getId(),
                        member.getUser().getFullName(),
                        member.getUser().getAvatarUrl(),
                        member.getRole()))
                .toList();
    }

    @Transactional
    public void removeMember(String email, UUID groupId, UUID memberId) {
        Group group = requireVisibleGroup(groupId);
        User moderator = findActiveUser(email);
        requireModerator(group, moderator);
        GroupMember member = memberRepository.findById_GroupIdAndId_UserId(groupId, memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group member not found"));
        if ("OWNER".equals(member.getRole()) || ownerOf(group, member.getUser())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The group owner cannot be removed");
        }
        if (!ownerOf(group, moderator) && !"MEMBER".equals(member.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Moderators can only remove regular members");
        }
        memberRepository.delete(member);
    }

    public List<PostResponse> listGroupPosts(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        User viewer = findOptionalActiveUser(email);
        GroupMember member = viewer == null ? null : memberRepository
                .findById_GroupIdAndId_UserId(groupId, viewer.getId()).orElse(null);
        if (group.getVisibility() == GroupVisibility.PRIVATE
                && member == null && !ownerOf(group, viewer) && !isGlobalModerator(viewer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Posts are only visible to members. Request to join and wait for an admin to approve your request.");
        }
        return postService.listPostsByGroup(groupId, email);
    }

    public List<PostResponse> listPublicGroupPosts(String email) {
        List<Group> visibleGroups = groupRepository.findByVisibilityAndHiddenFalse(GroupVisibility.PUBLIC);
        List<UUID> visibleGroupIds = visibleGroups.stream().map(Group::getId).toList();
        return postService.listPublicGroupPosts(visibleGroupIds, email);
    }

    public List<PostResponse> listPendingPosts(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        requireModerator(group, findActiveUser(email));
        return postService.listGroupPostsByStatus(groupId, GroupPostStatus.PENDING, email);
    }

    public List<PostResponse> listRejectedPosts(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        requireModerator(group, findActiveUser(email));
        return postService.listGroupPostsByStatus(groupId, GroupPostStatus.REJECTED, email);
    }

    public List<PostResponse> listHiddenPosts(String email, UUID groupId) {
        Group group = requireVisibleGroup(groupId);
        requireModerator(group, findActiveUser(email));
        return postService.listHiddenGroupPosts(groupId, email);
    }

    @Transactional
    public PostResponse createPost(
            String email, UUID groupId, PostRequest request) {
        User author = findActiveUser(email);
        Group group = requireVisibleGroup(groupId);
        requireMembership(group, author);
        Post post = new Post();
        post.setGroup(group);
        post.setAuthor(author);
        post.setContent(request.content().trim());
        post.setStatus(shouldRequireApproval(group, author) ? GroupPostStatus.PENDING : GroupPostStatus.APPROVED);
        post = postRepository.saveAndFlush(post);
        savePostImage(post, request.imageUrl());
        return postService.toPostResponse(post, author.getId());
    }

    @Transactional
    public PostResponse updatePost(
            String email, UUID groupId, UUID postId, PostRequest request) {
        User editor = findActiveUser(email);
        Group group = requireVisibleGroup(groupId);
        Post post = findPost(groupId, postId);
        if (!isPostAuthor(post, editor)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot edit this group post");
        }
        post.setContent(request.content().trim());
        post.setStatus(shouldRequireApproval(group, editor) ? GroupPostStatus.PENDING : GroupPostStatus.APPROVED);
        postImageRepository.deleteByPost_Id(postId);
        savePostImage(post, request.imageUrl());
        return postService.toPostResponse(postRepository.save(post), editor.getId());
    }

    @Transactional
    public void deletePost(String email, UUID groupId, UUID postId) {
        User user = findActiveUser(email);
        Group group = requireVisibleGroup(groupId);
        Post post = findPost(groupId, postId);
        if (!isPostAuthor(post, user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot delete this group post");
        }
        postRepository.delete(post);
    }

    @Transactional
    public void hidePost(String email, UUID groupId, UUID postId) {
        Group group = requireVisibleGroup(groupId);
        User moderator = findActiveUser(email);
        requireModerator(group, moderator);
        Post post = findPost(groupId, postId);
        post.setHidden(true);
        postRepository.save(post);
    }

    @Transactional
    public PostResponse restorePost(String email, UUID groupId, UUID postId) {
        Group group = requireVisibleGroup(groupId);
        User moderator = findActiveUser(email);
        requireModerator(group, moderator);
        Post post = postRepository.findByIdAndGroup_IdAndHiddenTrue(postId, groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hidden group post not found"));
        post.setHidden(false);
        return postService.toPostResponse(postRepository.save(post), moderator.getId());
    }

    @Transactional
    public PostResponse reviewPost(String email, UUID groupId, UUID postId, GroupPostStatus decision) {
        Group group = requireVisibleGroup(groupId);
        User moderator = findActiveUser(email);
        requireModerator(group, moderator);
        if (decision != GroupPostStatus.APPROVED && decision != GroupPostStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Review decision must be APPROVED or REJECTED");
        }
        Post post = findPost(groupId, postId);
        if (post.getStatus() != GroupPostStatus.PENDING
                && !(decision == GroupPostStatus.APPROVED && post.getStatus() == GroupPostStatus.REJECTED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending or rejected posts can be reviewed");
        }
        post.setStatus(decision);
        return postService.toPostResponse(postRepository.save(post), moderator.getId());
    }

    private void applyRequest(Group group, GroupRequest request, boolean creating) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found"));
        group.setName(request.name().trim());
        group.setDescription(request.description() == null ? null : request.description().trim());
        group.setCategory(category);
        group.setVisibility(request.visibility());
        group.setAvatarUrl(request.avatarUrl());
        group.setCoverUrl(request.coverUrl());
        if (request.requirePostApproval() != null) {
            group.setRequirePostApproval(request.requirePostApproval());
        } else if (creating) {
            group.setRequirePostApproval(true);
        }
    }

    private GroupResponse toResponse(GroupProjection group) {
        return toResponse(group, false);
    }

    private GroupResponse toResponse(GroupProjection group, boolean member) {
        return new GroupResponse(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getAvatarUrl(),
                group.getCoverUrl(),
                group.getCategoryId(),
                group.getCategoryName(),
                GroupVisibility.valueOf(group.getVisibility()),
                Boolean.TRUE.equals(group.getRequirePostApproval()),
                group.getOwnerName(),
                valueOrZero(group.getMemberCount()),
                valueOrZero(group.getPostCount()),
                member ? "MEMBER" : null,
                member,
                null,
                group.getCreatedAt());
    }

    private GroupResponse toResponse(Group group, String role, boolean member, String requestStatus) {
        return new GroupResponse(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getAvatarUrl(),
                group.getCoverUrl(),
                group.getCategory() == null ? null : group.getCategory().getId(),
                group.getCategory() == null ? null : group.getCategory().getName(),
                group.getVisibility(),
                group.isRequirePostApproval(),
                group.getOwner() == null ? "Otech member" : group.getOwner().getFullName(),
                memberRepository.countById_GroupId(group.getId())
                        + (group.getOwner() != null
                                && !memberRepository.existsById_GroupIdAndId_UserId(
                                        group.getId(), group.getOwner().getId()) ? 1 : 0),
                postRepository.countByGroup_IdAndStatusAndHiddenFalse(group.getId(), GroupPostStatus.APPROVED),
                role,
                member,
                requestStatus,
                group.getCreatedAt());
    }

    private void savePostImage(Post post, String imageUrl) {
        if (imageUrl != null && !imageUrl.isBlank()) {
            PostImage image = new PostImage();
            image.setPost(post);
            image.setImageUrl(imageUrl.trim());
            postImageRepository.save(image);
        }
    }

    private void saveMembership(Group group, User user, String role) {
        GroupMember member = new GroupMember();
        member.setId(new GroupMemberId(group.getId(), user.getId()));
        member.setGroup(group);
        member.setUser(user);
        member.setRole(role);
        memberRepository.save(member);
    }

    private boolean shouldRequireApproval(Group group, User author) {
        return group.isRequirePostApproval() && !ownerOf(group, author) && !isModerator(group, author);
    }

    private void requireMembership(Group group, User user) {
        if (!ownerOf(group, user)
                && !memberRepository.existsById_GroupIdAndId_UserId(group.getId(), user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Join the group before posting");
        }
    }

    private void requireModerator(Group group, User user) {
        if (!isModerator(group, user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Group moderator access required");
        }
    }

    private boolean isModerator(Group group, User user) {
        if (ownerOf(group, user) || isGlobalModerator(user)) {
            return true;
        }
        return memberRepository.findById_GroupIdAndId_UserId(group.getId(), user.getId())
                .map(member -> "OWNER".equals(member.getRole()) || "MODERATOR".equals(member.getRole()))
                .orElse(false);
    }

    private boolean isGlobalModerator(User user) {
        return user != null && user.getRole() != null
                && (user.getRole().getName() == RoleName.MANAGER
                        || user.getRole().getName() == RoleName.ADMIN);
    }

    private boolean isAdministrator(User user) {
        return user.getRole() != null && user.getRole().getName() == RoleName.ADMIN;
    }

    private boolean ownerOf(Group group, User user) {
        return user != null && group.getOwner() != null && group.getOwner().getId().equals(user.getId());
    }

    private Group requireVisibleGroup(UUID groupId) {
        Group group = findGroup(groupId);
        if (group.isHidden()) {
            throw groupNotFound();
        }
        return group;
    }

    private Group findGroup(UUID groupId) {
        return groupRepository.findById(groupId).orElseThrow(GroupService::groupNotFound);
    }

    private Post findPost(UUID groupId, UUID postId) {
        return postRepository.findByIdAndGroup_IdAndHiddenFalse(postId, groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group post not found"));
    }

    private boolean isPostAuthor(Post post, User user) {
        return post.getAuthor() != null && post.getAuthor().getId().equals(user.getId());
    }

    private User findActiveUser(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is not active");
        }
        return user;
    }

    private User findOptionalActiveUser(String email) {
        if (email == null) {
            return null;
        }
        return userRepository.findByEmailIgnoreCase(email)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .orElse(null);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or page size");
        }
    }

    private long valueOrZero(Long value) {
        return value == null ? 0 : value;
    }

    private static ResponseStatusException groupNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found");
    }
}

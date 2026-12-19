package com.vn.otech.post.service;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Comment;
import com.vn.otech.entity.GroupVisibility;
import com.vn.otech.entity.Post;
import com.vn.otech.entity.PostImage;
import com.vn.otech.entity.PostLike;
import com.vn.otech.entity.PostLikeId;
import com.vn.otech.entity.PostShare;
import com.vn.otech.entity.GroupPostStatus;
import com.vn.otech.entity.NotificationType;
import com.vn.otech.entity.User;
import com.vn.otech.group.repository.GroupMemberRepository;
import com.vn.otech.notification.service.NotificationService;
import com.vn.otech.post.dto.CommentRequest;
import com.vn.otech.post.dto.CommentResponse;
import com.vn.otech.post.dto.PostInteractionResponse;
import com.vn.otech.post.dto.PostRequest;
import com.vn.otech.post.dto.PostResponse;
import com.vn.otech.post.repository.CommentRepository;
import com.vn.otech.post.repository.PostCount;
import com.vn.otech.post.repository.PostImageRepository;
import com.vn.otech.post.repository.PostLikeRepository;
import com.vn.otech.post.repository.PostRepository;
import com.vn.otech.post.repository.PostShareRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class PostService {
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final PostLikeRepository postLikeRepository;
    private final CommentRepository commentRepository;
    private final PostImageRepository postImageRepository;
    private final PostShareRepository postShareRepository;
    private final NotificationService notificationService;
    private final GroupMemberRepository groupMemberRepository;

    public PostService(
            PostRepository postRepository,
            UserRepository userRepository,
            PostLikeRepository postLikeRepository,
            CommentRepository commentRepository,
            PostImageRepository postImageRepository,
            PostShareRepository postShareRepository,
            NotificationService notificationService,
            GroupMemberRepository groupMemberRepository) {
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.postLikeRepository = postLikeRepository;
        this.commentRepository = commentRepository;
        this.postImageRepository = postImageRepository;
        this.postShareRepository = postShareRepository;
        this.notificationService = notificationService;
        this.groupMemberRepository = groupMemberRepository;
    }

    public List<PostResponse> listPosts() {
        return listPosts(null);
    }

    public List<PostResponse> listPosts(String email) {
        UUID viewerId = email == null ? null : findActiveUser(email).getId();
        return toResponses(postRepository.findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc(), viewerId);
    }

    public List<PostResponse> listPostsByAuthor(UUID authorId) {
        return toResponses(postRepository.findByAuthor_IdAndGroupIsNullAndHiddenFalseOrderByCreatedAtDesc(authorId), null);
    }

    public List<PostResponse> searchPosts(String query, String email, Pageable pageable) {
        String normalizedQuery = query == null ? "" : query.trim();
        if (normalizedQuery.isEmpty()) {
            return List.of();
        }
        UUID viewerId = email == null ? null : findActiveUser(email).getId();
        return toResponses(
                postRepository.findByGroupIsNullAndHiddenFalseAndContentContainingIgnoreCaseAndAuthor_StatusOrderByCreatedAtDesc(
                        normalizedQuery, AccountStatus.ACTIVE, pageable)
                        .getContent(),
                viewerId);
    }

    public List<PostResponse> listPostsByGroup(UUID groupId, String email) {
        User viewer = email == null ? null : findActiveUser(email);
        List<Post> posts = postRepository.findByGroup_IdAndHiddenFalseOrderByCreatedAtDesc(groupId).stream()
                .filter(post -> post.getStatus() == GroupPostStatus.APPROVED
                        || (viewer != null && post.getAuthor() != null
                                && post.getAuthor().getId().equals(viewer.getId())))
                .toList();
        return toResponses(posts, viewer == null ? null : viewer.getId());
    }

    public List<PostResponse> listGroupPostsByStatus(
            UUID groupId, GroupPostStatus status, String email) {
        UUID viewerId = email == null ? null : findActiveUser(email).getId();
        return toResponses(
                postRepository.findByGroup_IdAndStatusAndHiddenFalseOrderByCreatedAtDesc(groupId, status),
                viewerId);
    }

    public List<PostResponse> listHiddenGroupPosts(UUID groupId, String email) {
        UUID viewerId = email == null ? null : findActiveUser(email).getId();
        return toResponses(postRepository.findByGroup_IdAndHiddenTrueOrderByCreatedAtDesc(groupId), viewerId);
    }

    public PostResponse toPostResponse(Post post, UUID viewerId) {
        return toResponses(List.of(post), viewerId).getFirst();
    }

    public PostResponse getPostById(String email, UUID postId) {
        User viewer = email == null ? null : findActiveUser(email);
        Post post = findVisiblePost(postId, viewer);
        return toResponses(List.of(post), viewer == null ? null : viewer.getId()).getFirst();
    }

    public List<PostResponse> listPublicGroupPosts(List<UUID> groupIds, String email) {
        UUID viewerId = email == null ? null : findActiveUser(email).getId();
        if (groupIds.isEmpty()) {
            return List.of();
        }
        return toResponses(
                postRepository.findByGroup_IdInAndStatusAndHiddenFalseOrderByCreatedAtDesc(
                        groupIds, GroupPostStatus.APPROVED),
                viewerId);
    }

    @Transactional
    public PostResponse create(String email, PostRequest request) {
        User author = findActiveUser(email);
        Post post = new Post();
        post.setAuthor(author);
        post.setContent(request.content().trim());
        post.setHidden(false);
        post = postRepository.saveAndFlush(post);
        replaceImage(post, request.imageUrl());
        return toResponses(List.of(post), author.getId()).getFirst();
    }

    @Transactional
    public PostResponse update(String email, UUID postId, PostRequest request) {
        User author = findActiveUser(email);
        Post post = requireOwner(findRegularVisiblePost(postId, author), author);
        post.setContent(request.content().trim());
        post = postRepository.saveAndFlush(post);
        replaceImage(post, request.imageUrl());
        return toResponses(List.of(post), author.getId()).getFirst();
    }

    @Transactional
    public void delete(String email, UUID postId) {
        User author = findActiveUser(email);
        Post post = requireOwner(findRegularVisiblePost(postId, author), author);
        post.setHidden(true);
        postRepository.save(post);
    }

    @Transactional
    public PostInteractionResponse like(String email, UUID postId) {
        User user = findActiveUser(email);
        Post post = findVisiblePost(postId, user);
        if (!postLikeRepository.existsByUser_IdAndPost_Id(user.getId(), postId)) {
            PostLike like = new PostLike();
            like.setId(new PostLikeId(user.getId(), postId));
            like.setUser(user);
            like.setPost(post);
            postLikeRepository.save(like);
            if (post.getAuthor() != null && !post.getAuthor().getId().equals(user.getId())) {
                notificationService.create(
                        post.getAuthor(),
                        NotificationType.LIKE_POST,
                        "New like",
                        user.getFullName() + " liked your post.",
                        post.getId());
            }
        }
        return interactions(postId, user.getId());
    }

    @Transactional
    public PostInteractionResponse unlike(String email, UUID postId) {
        User user = findActiveUser(email);
        findVisiblePost(postId, user);
        postLikeRepository.deleteByUser_IdAndPost_Id(user.getId(), postId);
        return interactions(postId, user.getId());
    }

    public List<CommentResponse> listComments(String email, UUID postId) {
        User viewer = email == null ? null : findActiveUser(email);
        findVisiblePost(postId, viewer);
        return commentRepository.findByPost_IdOrderByCreatedAtAsc(postId).stream()
                .map(this::toCommentResponse)
                .map(comment -> comment.hidden()
                    ? new CommentResponse(
                            comment.id(),
                            comment.parentCommentId(),
                            null,
                            null,
                            null,
                            null,
                            null,
                            true
                    )
                    : comment)
                .toList();
    }

    @Transactional
    public CommentResponse createComment(String email, UUID postId, CommentRequest request) {
        User user = findActiveUser(email);
        Post post = findVisiblePost(postId, user);
        Comment parent = request.parentCommentId() == null
                ? null
                : findVisibleComment(request.parentCommentId());
        if (parent != null && !parent.getPost().getId().equals(postId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found");
        }

        Comment comment = new Comment();
        comment.setUser(user);
        comment.setPost(post);
        comment.setParentComment(parent);
        comment.setContent(request.content().trim());
        comment.setHidden(false);
        Comment savedComment = commentRepository.save(comment);
        if (post.getAuthor() != null && !post.getAuthor().getId().equals(user.getId())) {
            notificationService.create(
                    post.getAuthor(),
                    NotificationType.COMMENT_POST,
                    "New comment",
                    user.getFullName() + ": " + shorten(savedComment.getContent()),
                    post.getId());
        }
        return toCommentResponse(savedComment);
    }

    @Transactional
    public CommentResponse updateComment(String email, UUID postId, UUID commentId, CommentRequest request) {
        User user = findActiveUser(email);
        findVisiblePost(postId, user);
        Comment comment = requireOwner(findVisibleComment(commentId), user);
        if (!comment.getPost().getId().equals(postId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found");
        }
        comment.setContent(request.content().trim());
        Comment savedComment = commentRepository.save(comment);
        return toCommentResponse(savedComment);
    }

    @Transactional
    public PostInteractionResponse deleteComment(String email, UUID postId, UUID commentId) {
        User user = findActiveUser(email);
        findVisiblePost(postId, user);
        Comment comment = requireOwner(findVisibleComment(commentId), user);
        if (!comment.getPost().getId().equals(postId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found");
        }
        comment.setHidden(true);
        commentRepository.save(comment);
        return interactions(postId, user.getId());
    }

    public PostInteractionResponse getInteractions(String email, UUID postId) {
        User user = email == null ? null : findActiveUser(email);
        findVisiblePost(postId, user);
        return interactions(postId, user == null ? null : user.getId());
    }

    @Transactional
    public PostInteractionResponse share(String email, UUID postId) {
        User user = findActiveUser(email);
        Post post = findVisiblePost(postId, user);
        if (!postShareRepository.existsByUser_IdAndPost_Id(user.getId(), postId)) {
            PostShare share = new PostShare();
            share.setUser(user);
            share.setPost(post);
            postShareRepository.save(share);
        }
        return interactions(postId, user.getId());
    }

    private List<PostResponse> toResponses(List<Post> posts, UUID viewerId) {
        if (posts.isEmpty()) {
            return List.of();
        }
        List<UUID> postIds = posts.stream().map(Post::getId).toList();
        Map<UUID, List<String>> images = postImageRepository.findByPost_IdInOrderByIdAsc(postIds).stream()
                .collect(Collectors.groupingBy(
                        image -> image.getPost().getId(),
                        Collectors.mapping(PostImage::getImageUrl, Collectors.toList())));
        Map<UUID, Long> likes = toCountMap(postLikeRepository.countByPostIds(postIds));
        Map<UUID, Long> comments = toCountMap(commentRepository.countByPostIds(postIds));
        Map<UUID, Long> shares = toCountMap(postShareRepository.countByPostIds(postIds));
        Set<UUID> likedPostIds = viewerId == null
                ? Set.of()
                : postLikeRepository.findLikedPostIds(viewerId, postIds);

        return posts.stream()
                .map(post -> toResponse(post, images, likes, comments, shares, likedPostIds))
                .toList();
    }

    private PostResponse toResponse(
            Post post,
            Map<UUID, List<String>> images,
            Map<UUID, Long> likes,
            Map<UUID, Long> comments,
            Map<UUID, Long> shares,
            Set<UUID> likedPostIds) {
        User author = post.getAuthor();
        String authorName = author == null ? "Otech member" : author.getFullName();
        String handle = author == null ? "" : "@" + author.getEmail().split("@", 2)[0];
        String avatarUrl = author == null || author.getAvatarUrl() == null ? "" : author.getAvatarUrl();
        List<String> imageUrls = images.getOrDefault(post.getId(), List.of());
        return new PostResponse(
                post.getId(),
                post.getGroup() == null ? null : post.getGroup().getId(),
                author == null ? null : author.getId(),
                authorName,
                handle,
                formatAge(post.getCreatedAt()),
                avatarUrl,
                imageUrls,
                post.getContent(),
                post.getGroup() == null ? "Community post" : post.getGroup().getName(),
                post.getStatus(),
                likes.getOrDefault(post.getId(), 0L),
                comments.getOrDefault(post.getId(), 0L),
                shares.getOrDefault(post.getId(), 0L),
                author != null && likedPostIds.contains(post.getId())
        );
    }

    private Map<UUID, Long> toCountMap(List<PostCount> counts) {
        return counts.stream().collect(Collectors.toMap(PostCount::postId, PostCount::count));
    }

    private PostInteractionResponse interactions(UUID postId, UUID userId) {
        return new PostInteractionResponse(
                postLikeRepository.countByPost_Id(postId),
                commentRepository.countByPost_Id(postId),
                postShareRepository.countByPost_Id(postId),
                userId != null && postLikeRepository.existsByUser_IdAndPost_Id(userId, postId));
    }

    private void replaceImage(Post post, String imageUrl) {
        postImageRepository.deleteByPost_Id(post.getId());
        if (imageUrl != null && !imageUrl.isBlank()) {
            PostImage image = new PostImage();
            image.setPost(post);
            image.setImageUrl(imageUrl.trim());
            postImageRepository.save(image);
        }
    }

    private CommentResponse toCommentResponse(Comment comment) {
        User author = comment.getUser();
        return new CommentResponse(
                comment.getId(),
                comment.getParentComment() == null ? null : comment.getParentComment().getId(),
                author == null ? null : author.getId(),
                author == null ? "Otech member" : author.getFullName(),
                author == null || author.getAvatarUrl() == null ? "" : author.getAvatarUrl(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.isHidden());
    }

    private Post findRegularVisiblePost(UUID postId, User viewer) {
        Post post = findVisiblePost(postId, viewer);
        if (post.getGroup() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
        }
        return post;
    }

    private Post findVisiblePost(UUID postId, User viewer) {
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found"));
        if (post.isHidden()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
        }
        if (post.getGroup() != null) {
            var group = post.getGroup();
            if (group.isHidden() || post.getStatus() != GroupPostStatus.APPROVED) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
            }
            boolean owner = group.getOwner() != null
                    && viewer != null
                    && group.getOwner().getId().equals(viewer.getId());
            if (group.getVisibility() == GroupVisibility.PRIVATE
                    && !owner
                    && (viewer == null
                            || !groupMemberRepository.existsById_GroupIdAndId_UserId(
                                    group.getId(), viewer.getId()))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
            }
        }
        return post;
    }

    private Comment findVisibleComment(UUID commentId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found"));
        if (comment.isHidden() || comment.getPost() == null || comment.getPost().isHidden()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Comment not found");
        }
        return comment;
    }

    private Post requireOwner(Post post, User user) {
        if (post.getAuthor() == null || !post.getAuthor().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot manage this post");
        }
        return post;
    }

    private Comment requireOwner(Comment comment, User user) {
        if (comment.getUser() == null || !comment.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot manage this comment");
        }
        return comment;
    }

    private User findActiveUser(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not active");
        }
        return user;
    }

    private String shorten(String content) {
        return content.length() > 120 ? content.substring(0, 117) + "..." : content;
    }

    private String formatAge(LocalDateTime createdAt) {
        if (createdAt == null) {
            return "Recently";
        }
        long minutes = Math.max(0, Duration.between(createdAt, LocalDateTime.now()).toMinutes());
        if (minutes < 60) {
            return minutes + " min ago";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + " hr ago";
        }
        return (hours / 24) + " days ago";
    }
}

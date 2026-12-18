package com.vn.otech.post.repository;

import com.vn.otech.entity.Post;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.GroupPostStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.domain.Specification;

public interface PostRepository extends JpaRepository<Post, UUID>, JpaSpecificationExecutor<Post> {
    @EntityGraph(attributePaths = "author")
    List<Post> findByGroupIsNullAndHiddenFalseOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "author")
    List<Post> findByAuthor_IdAndGroupIsNullAndHiddenFalseOrderByCreatedAtDesc(UUID authorId);

    @EntityGraph(attributePaths = "author")
    Page<Post> findByGroupIsNullAndHiddenFalseAndContentContainingIgnoreCaseAndAuthor_StatusOrderByCreatedAtDesc(
            String content, AccountStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"author", "group"})
    List<Post> findByGroup_IdInAndHiddenFalseOrderByCreatedAtDesc(List<UUID> groupIds);

    @EntityGraph(attributePaths = {"author", "group"})
    List<Post> findByGroup_IdInAndStatusAndHiddenFalseOrderByCreatedAtDesc(
            List<UUID> groupIds, GroupPostStatus status);

    @EntityGraph(attributePaths = {"author", "group"})
    List<Post> findByGroup_IdAndHiddenFalseOrderByCreatedAtDesc(UUID groupId);

    @EntityGraph(attributePaths = {"author", "group"})
    List<Post> findByGroup_IdAndHiddenTrueOrderByCreatedAtDesc(UUID groupId);

    @EntityGraph(attributePaths = {"author", "group"})
    List<Post> findByGroup_IdAndStatusAndHiddenFalseOrderByCreatedAtDesc(UUID groupId, GroupPostStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Post> findByIdAndGroup_IdAndHiddenFalse(UUID postId, UUID groupId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Post> findByIdAndGroup_IdAndHiddenTrue(UUID postId, UUID groupId);

    long countByGroup_IdAndStatusAndHiddenFalse(UUID groupId, GroupPostStatus status);

    @Override
    @EntityGraph(attributePaths = "author")
    Page<Post> findAll(Specification<Post> specification, Pageable pageable);

    long countByGroupIsNull();

    long countByGroupIsNullAndHiddenTrue();
}

package com.vn.otech.market.repository;

import com.vn.otech.market.entity.ConversationProductChangeRequest;
import com.vn.otech.market.entity.ConversationProductChangeRequestStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationProductChangeRequestRepository
        extends JpaRepository<ConversationProductChangeRequest, UUID> {
    @EntityGraph(attributePaths = {"conversation", "currentProduct", "requestedProduct", "requestedBy"})
    List<ConversationProductChangeRequest> findByConversation_IdInOrderByCreatedAtDescIdDesc(
            Collection<UUID> conversationIds);

    @EntityGraph(attributePaths = {"conversation", "currentProduct", "requestedProduct", "requestedBy"})
    Optional<ConversationProductChangeRequest> findFirstByConversation_IdOrderByCreatedAtDescIdDesc(
            UUID conversationId);

    @EntityGraph(attributePaths = {"conversation", "currentProduct", "requestedProduct", "requestedBy"})
    Optional<ConversationProductChangeRequest> findFirstByConversation_IdAndStatusOrderByCreatedAtDescIdDesc(
            UUID conversationId, ConversationProductChangeRequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"conversation", "currentProduct", "requestedProduct", "requestedBy"})
    @Query("""
            select request from ConversationProductChangeRequest request
            where request.id = :requestId
              and request.conversation.id = :conversationId
            """)
    Optional<ConversationProductChangeRequest> findByIdAndConversationIdForUpdate(
            @Param("requestId") UUID requestId,
            @Param("conversationId") UUID conversationId);
}

package com.vn.otech.market.repository;

import com.vn.otech.market.entity.ProductTransaction;
import com.vn.otech.market.entity.ProductTransactionStatus;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductTransactionRepository extends JpaRepository<ProductTransaction, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"product", "buyer", "seller", "conversation"})
    @Query("select transaction from ProductTransaction transaction where transaction.id = :id")
    Optional<ProductTransaction> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"product", "buyer", "seller", "conversation"})
    List<ProductTransaction> findByConversation_IdOrderByCreatedAtDescIdDesc(UUID conversationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"product", "buyer", "seller", "conversation"})
    @Query("""
            select transaction from ProductTransaction transaction
            where transaction.conversation.id = :conversationId
              and transaction.status = :status
            """)
    Optional<ProductTransaction> findByConversationIdAndStatusForUpdate(
            @Param("conversationId") UUID conversationId,
            @Param("status") ProductTransactionStatus status);

    @EntityGraph(attributePaths = {"product", "buyer", "seller", "conversation"})
    Optional<ProductTransaction> findFirstByProduct_IdAndBuyer_IdAndStatusOrderByCompletedAtDesc(
            UUID productId, UUID buyerId, ProductTransactionStatus status);

    @EntityGraph(attributePaths = {"product", "buyer", "seller", "conversation"})
    Optional<ProductTransaction> findFirstByConversation_IdOrderByCreatedAtDescIdDesc(UUID conversationId);
}

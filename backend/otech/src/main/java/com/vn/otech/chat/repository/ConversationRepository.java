package com.vn.otech.chat.repository;

import com.vn.otech.entity.Conversation;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select conversation from Conversation conversation where conversation.id = :id")
    Optional<Conversation> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"product", "product.seller"})
    @Query("""
            select c from Conversation c
            where (select count(cp.user.id) from ConversationParticipant cp
                   where cp.conversation = c and cp.user.id in (:firstUserId, :secondUserId)) = 2
              and (select count(cp.user.id) from ConversationParticipant cp
                   where cp.conversation = c) = 2
            order by c.createdAt desc, c.id desc
            """)
    List<Conversation> findDirectConversations(
            @Param("firstUserId") UUID firstUserId,
            @Param("secondUserId") UUID secondUserId);
}

package com.vn.otech.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.chat.repository.ConversationParticipantRepository;
import com.vn.otech.chat.repository.ConversationRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Conversation;
import com.vn.otech.entity.ConversationParticipant;
import com.vn.otech.entity.Product;
import com.vn.otech.entity.ProductStatus;
import com.vn.otech.entity.User;
import com.vn.otech.billing.service.BillingClock;
import com.vn.otech.market.dto.ProductReviewRequest;
import com.vn.otech.market.entity.ProductReview;
import com.vn.otech.market.entity.ProductTransaction;
import com.vn.otech.market.entity.ProductTransactionStatus;
import com.vn.otech.market.entity.ConversationProductChangeRequest;
import com.vn.otech.market.entity.ConversationProductChangeRequestStatus;
import com.vn.otech.market.repository.ProductRepository;
import com.vn.otech.market.repository.ProductReviewRepository;
import com.vn.otech.market.repository.ProductTransactionRepository;
import com.vn.otech.market.repository.ConversationProductChangeRequestRepository;
import com.vn.otech.market.repository.ProductImageRepository;
import com.vn.otech.market.service.ProductTransactionService;
import com.vn.otech.notification.service.NotificationService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductTransactionServiceTest {
    @Mock private ProductRepository productRepository;
    @Mock private ProductReviewRepository reviewRepository;
    @Mock private ProductTransactionRepository transactionRepository;
    @Mock private ConversationProductChangeRequestRepository productChangeRequestRepository;
    @Mock private ConversationRepository conversationRepository;
    @Mock private ConversationParticipantRepository participantRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductImageRepository productImageRepository;
    @Mock private NotificationService notificationService;
    @Mock private BillingClock billingClock;
    @InjectMocks private ProductTransactionService transactionService;

    @Test
    void completesTransactionWithoutChangingListingStatus() {
        UUID productId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product product = new Product();
        product.setId(productId);
        product.setSeller(seller);
        product.setStatus(ProductStatus.SELLING);
        Conversation conversation = new Conversation();
        conversation.setId(conversationId);
        conversation.setProduct(product);
        List<ConversationParticipant> participants = List.of(
                participant(buyer), participant(seller));
        AtomicReference<ProductTransaction> persistedTransaction = new AtomicReference<>();
        LocalDateTime completedAt = LocalDateTime.of(2026, 11, 24, 12, 0);

        when(userRepository.findByEmailIgnoreCase(buyer.getEmail())).thenReturn(Optional.of(buyer));
        when(userRepository.findByEmailIgnoreCase(seller.getEmail())).thenReturn(Optional.of(seller));
        when(conversationRepository.findByIdForUpdate(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversation_IdIn(List.of(conversationId))).thenReturn(participants);
        when(productRepository.findWithSellerAndCategoryByIdForUpdate(productId)).thenReturn(Optional.of(product));
        when(transactionRepository.findByConversationIdAndStatusForUpdate(
                conversationId, ProductTransactionStatus.PENDING))
                .thenAnswer(invocation -> Optional.ofNullable(persistedTransaction.get()));
        when(transactionRepository.findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversationId))
                .thenAnswer(invocation -> Optional.ofNullable(persistedTransaction.get()));
        when(transactionRepository.saveAndFlush(any(ProductTransaction.class))).thenAnswer(invocation -> {
            ProductTransaction saved = invocation.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            persistedTransaction.set(saved);
            return saved;
        });
        when(billingClock.now()).thenReturn(completedAt);

        var buyerConfirmation = transactionService.confirmTransaction(buyer.getEmail(), conversationId);
        assertEquals(ProductTransactionStatus.PENDING, buyerConfirmation.status());
        assertTrue(buyerConfirmation.currentUserConfirmed());
        assertFalse(buyerConfirmation.otherPartyConfirmed());
        assertEquals(ProductStatus.SELLING, product.getStatus());

        var sellerConfirmation = transactionService.confirmTransaction(seller.getEmail(), conversationId);
        assertEquals(ProductTransactionStatus.COMPLETED, sellerConfirmation.status());
        assertTrue(sellerConfirmation.currentUserConfirmed());
        assertTrue(sellerConfirmation.otherPartyConfirmed());
        assertEquals(ProductStatus.SELLING, product.getStatus());
        assertEquals(completedAt, sellerConfirmation.completedAt());
        verify(productRepository, never()).save(product);
    }

    @Test
    void sellerCanCancelPendingTransactionAndWithdrawPendingProductChange() {
        UUID productId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product product = product(productId, seller);
        Product requestedProduct = product(UUID.randomUUID(), seller);
        Conversation conversation = new Conversation();
        conversation.setId(conversationId);
        conversation.setProduct(product);
        ProductTransaction transaction = transaction(conversation, product, buyer, seller);
        ConversationProductChangeRequest changeRequest = new ConversationProductChangeRequest();
        changeRequest.setConversation(conversation);
        changeRequest.setCurrentProduct(product);
        changeRequest.setRequestedProduct(requestedProduct);
        changeRequest.setRequestedBy(buyer);
        LocalDateTime cancelledAt = LocalDateTime.of(2026, 12, 17, 1, 0);

        when(userRepository.findByEmailIgnoreCase(seller.getEmail())).thenReturn(Optional.of(seller));
        when(conversationRepository.findByIdForUpdate(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversation_IdIn(List.of(conversationId)))
                .thenReturn(List.of(participant(buyer), participant(seller)));
        when(transactionRepository.findByConversationIdAndStatusForUpdate(
                conversationId, ProductTransactionStatus.PENDING)).thenReturn(Optional.of(transaction));
        when(transactionRepository.saveAndFlush(transaction)).thenReturn(transaction);
        when(productChangeRequestRepository.findFirstByConversation_IdAndStatusOrderByCreatedAtDescIdDesc(
                conversationId, ConversationProductChangeRequestStatus.PENDING))
                .thenReturn(Optional.of(changeRequest));
        when(productChangeRequestRepository.saveAndFlush(changeRequest)).thenReturn(changeRequest);
        when(billingClock.now()).thenReturn(cancelledAt);

        var response = transactionService.cancelTransaction(seller.getEmail(), conversationId);

        assertEquals(ProductTransactionStatus.CANCELLED, response.status());
        assertEquals(ProductStatus.SELLING, product.getStatus());
        assertEquals(ConversationProductChangeRequestStatus.REPLACED, changeRequest.getStatus());
        assertEquals(cancelledAt, changeRequest.getRespondedAt());
    }

    @Test
    void buyerCanCancelPendingTransaction() {
        UUID productId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product product = product(productId, seller);
        Conversation conversation = new Conversation();
        conversation.setId(conversationId);
        conversation.setProduct(product);
        ProductTransaction transaction = transaction(conversation, product, buyer, seller);

        when(userRepository.findByEmailIgnoreCase(buyer.getEmail())).thenReturn(Optional.of(buyer));
        when(conversationRepository.findByIdForUpdate(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversation_IdIn(List.of(conversationId)))
                .thenReturn(List.of(participant(buyer), participant(seller)));
        when(transactionRepository.findByConversationIdAndStatusForUpdate(
                conversationId, ProductTransactionStatus.PENDING)).thenReturn(Optional.of(transaction));
        when(transactionRepository.saveAndFlush(transaction)).thenReturn(transaction);

        var response = transactionService.cancelTransaction(buyer.getEmail(), conversationId);

        assertEquals(ProductTransactionStatus.CANCELLED, response.status());
    }

    @Test
    void allowsOnlyTheCompletedTransactionBuyerToSubmitAProductReview() {
        UUID productId = UUID.randomUUID();
        UUID transactionId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product product = new Product();
        product.setId(productId);
        product.setSeller(seller);
        product.setStatus(ProductStatus.SOLD);
        ProductTransaction transaction = new ProductTransaction();
        transaction.setId(transactionId);
        transaction.setProduct(product);
        transaction.setBuyer(buyer);
        transaction.setSeller(seller);
        transaction.setStatus(ProductTransactionStatus.COMPLETED);
        AtomicReference<ProductReview> savedReview = new AtomicReference<>();

        when(userRepository.findByEmailIgnoreCase(buyer.getEmail())).thenReturn(Optional.of(buyer));
        when(transactionRepository.findByConversation_IdOrderByCreatedAtDescIdDesc(conversationId))
                .thenReturn(List.of(transaction));
        when(productRepository.findWithSellerAndCategoryByIdForUpdate(productId)).thenReturn(Optional.of(product));
        when(reviewRepository.existsByProduct_IdAndReviewer_Id(productId, buyer.getId())).thenReturn(false);
        when(reviewRepository.saveAndFlush(any(ProductReview.class))).thenAnswer(invocation -> {
            ProductReview review = invocation.getArgument(0);
            review.setId(UUID.randomUUID());
            review.setCreatedAt(LocalDateTime.of(2026, 11, 24, 12, 0));
            savedReview.set(review);
            return review;
        });
        when(productRepository.findWithSellerAndCategoryById(productId)).thenReturn(Optional.of(product));
        when(reviewRepository.findByProduct_IdOrderByCreatedAtDesc(productId))
                .thenAnswer(invocation -> List.of(savedReview.get()));
        when(reviewRepository.averageRating(productId)).thenReturn(4.0);

        var reviews = transactionService.createReview(
                buyer.getEmail(), conversationId, new ProductReviewRequest(4, "As described"));

        assertEquals(1, reviews.reviewCount());
        assertEquals(4.0, reviews.averageRating());
        assertEquals(4, reviews.reviews().getFirst().rating());
        assertEquals("As described", reviews.reviews().getFirst().comment());
    }

    @Test
    void sellersCannotReviewTheBuyersCompletedTransaction() {
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        ProductTransaction transaction = new ProductTransaction();
        transaction.setBuyer(buyer);
        transaction.setSeller(seller);
        transaction.setStatus(ProductTransactionStatus.COMPLETED);
        when(userRepository.findByEmailIgnoreCase(seller.getEmail())).thenReturn(Optional.of(seller));
        transaction.setId(UUID.randomUUID());
        transaction.setConversation(new Conversation());
        transaction.getConversation().setId(conversationId);
        when(transactionRepository.findByIdForUpdate(transaction.getId()))
                .thenReturn(Optional.of(transaction));

        org.springframework.web.server.ResponseStatusException error =
                org.junit.jupiter.api.Assertions.assertThrows(
                        org.springframework.web.server.ResponseStatusException.class,
                        () -> transactionService.createReview(
                                seller.getEmail(), conversationId, transaction.getId(),
                                new ProductReviewRequest(5, null)));

        assertEquals(org.springframework.http.HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(reviewRepository, never()).saveAndFlush(any(ProductReview.class));
    }

    @Test
    void approvingAProductChangeCancelsTheOldTransactionAndStartsTheNewOne() {
        UUID conversationId = UUID.randomUUID();
        UUID oldProductId = UUID.randomUUID();
        UUID newProductId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product oldProduct = product(oldProductId, seller);
        Product newProduct = product(newProductId, seller);
        Conversation conversation = new Conversation();
        conversation.setId(conversationId);
        conversation.setProduct(oldProduct);
        ProductTransaction oldTransaction = transaction(conversation, oldProduct, buyer, seller);
        ConversationProductChangeRequest changeRequest = new ConversationProductChangeRequest();
        changeRequest.setId(UUID.randomUUID());
        changeRequest.setConversation(conversation);
        changeRequest.setCurrentProduct(oldProduct);
        changeRequest.setRequestedProduct(newProduct);
        changeRequest.setRequestedBy(buyer);
        List<ConversationParticipant> participants = List.of(participant(buyer), participant(seller));

        when(userRepository.findByEmailIgnoreCase(seller.getEmail())).thenReturn(Optional.of(seller));
        when(conversationRepository.findByIdForUpdate(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversation_IdIn(List.of(conversationId))).thenReturn(participants);
        when(productChangeRequestRepository.findByIdAndConversationIdForUpdate(
                changeRequest.getId(), conversationId)).thenReturn(Optional.of(changeRequest));
        when(transactionRepository.findByConversationIdAndStatusForUpdate(
                conversationId, ProductTransactionStatus.PENDING)).thenReturn(Optional.of(oldTransaction));
        when(productRepository.findWithSellerAndCategoryByIdForUpdate(newProductId))
                .thenReturn(Optional.of(newProduct));
        when(transactionRepository.saveAndFlush(any(ProductTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(productChangeRequestRepository.saveAndFlush(changeRequest)).thenReturn(changeRequest);
        when(billingClock.now()).thenReturn(LocalDateTime.of(2026, 12, 17, 1, 0));
        when(productImageRepository.findByProductIdInOrderByDisplayOrderAsc(any()))
                .thenReturn(List.of());

        var response = transactionService.respondToProductChangeRequest(
                seller.getEmail(), conversationId, changeRequest.getId(), true);

        assertEquals(ConversationProductChangeRequestStatus.APPROVED, response.status());
        assertEquals(newProductId, conversation.getProduct().getId());
        assertEquals(ProductTransactionStatus.CANCELLED, oldTransaction.getStatus());
        verify(transactionRepository, org.mockito.Mockito.times(2))
                .saveAndFlush(any(ProductTransaction.class));
    }

    @Test
    void decliningAProductChangeKeepsTheCurrentProductAndPendingTransaction() {
        UUID conversationId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product oldProduct = product(UUID.randomUUID(), seller);
        Product newProduct = product(UUID.randomUUID(), seller);
        Conversation conversation = new Conversation();
        conversation.setId(conversationId);
        conversation.setProduct(oldProduct);
        ProductTransaction currentTransaction = transaction(conversation, oldProduct, buyer, seller);
        ConversationProductChangeRequest changeRequest = new ConversationProductChangeRequest();
        changeRequest.setId(UUID.randomUUID());
        changeRequest.setConversation(conversation);
        changeRequest.setCurrentProduct(oldProduct);
        changeRequest.setRequestedProduct(newProduct);
        changeRequest.setRequestedBy(buyer);

        when(userRepository.findByEmailIgnoreCase(seller.getEmail())).thenReturn(Optional.of(seller));
        when(conversationRepository.findByIdForUpdate(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversation_IdIn(List.of(conversationId)))
                .thenReturn(List.of(participant(buyer), participant(seller)));
        when(productChangeRequestRepository.findByIdAndConversationIdForUpdate(
                changeRequest.getId(), conversationId)).thenReturn(Optional.of(changeRequest));
        when(transactionRepository.findByConversationIdAndStatusForUpdate(
                conversationId, ProductTransactionStatus.PENDING)).thenReturn(Optional.of(currentTransaction));
        when(productChangeRequestRepository.saveAndFlush(changeRequest)).thenReturn(changeRequest);
        when(productImageRepository.findByProductIdInOrderByDisplayOrderAsc(any()))
                .thenReturn(List.of());

        var response = transactionService.respondToProductChangeRequest(
                seller.getEmail(), conversationId, changeRequest.getId(), false);

        assertEquals(ConversationProductChangeRequestStatus.REJECTED, response.status());
        assertEquals(oldProduct.getId(), conversation.getProduct().getId());
        assertEquals(ProductTransactionStatus.PENDING, currentTransaction.getStatus());
        verify(transactionRepository, never()).saveAndFlush(any(ProductTransaction.class));
    }

    @Test
    void buyerCanReviewCompletedProductFromTheProductPage() {
        UUID productId = UUID.randomUUID();
        User buyer = user("buyer@example.com");
        User seller = user("seller@example.com");
        Product product = product(productId, seller);
        product.setStatus(ProductStatus.SOLD);
        Conversation conversation = new Conversation();
        conversation.setId(UUID.randomUUID());
        ProductTransaction completedTransaction = transaction(conversation, product, buyer, seller);
        completedTransaction.setStatus(ProductTransactionStatus.COMPLETED);
        AtomicReference<ProductReview> savedReview = new AtomicReference<>();

        when(userRepository.findByEmailIgnoreCase(buyer.getEmail())).thenReturn(Optional.of(buyer));
        when(transactionRepository.findFirstByProduct_IdAndBuyer_IdAndStatusOrderByCompletedAtDesc(
                productId, buyer.getId(), ProductTransactionStatus.COMPLETED))
                .thenReturn(Optional.of(completedTransaction));
        when(productRepository.findWithSellerAndCategoryByIdForUpdate(productId))
                .thenReturn(Optional.of(product));
        when(reviewRepository.existsByProduct_IdAndReviewer_Id(productId, buyer.getId())).thenReturn(false);
        when(productRepository.findWithSellerAndCategoryById(productId)).thenReturn(Optional.of(product));
        when(reviewRepository.saveAndFlush(any(ProductReview.class))).thenAnswer(invocation -> {
            ProductReview review = invocation.getArgument(0);
            review.setId(UUID.randomUUID());
            review.setCreatedAt(LocalDateTime.of(2026, 12, 17, 1, 0));
            savedReview.set(review);
            return review;
        });
        when(reviewRepository.findByProduct_IdOrderByCreatedAtDesc(productId))
                .thenAnswer(invocation -> List.of(savedReview.get()));
        when(reviewRepository.averageRating(productId)).thenReturn(5.0);

        var response = transactionService.createProductReview(
                buyer.getEmail(), productId, new ProductReviewRequest(5, "Excellent"));

        assertEquals(1, response.reviewCount());
        assertEquals(5, response.reviews().getFirst().rating());
        assertEquals("Excellent", response.reviews().getFirst().comment());
    }

    private Product product(UUID productId, User seller) {
        Product product = new Product();
        product.setId(productId);
        product.setSeller(seller);
        product.setStatus(ProductStatus.SELLING);
        return product;
    }

    private ProductTransaction transaction(
            Conversation conversation, Product product, User buyer, User seller) {
        ProductTransaction transaction = new ProductTransaction();
        transaction.setId(UUID.randomUUID());
        transaction.setConversation(conversation);
        transaction.setProduct(product);
        transaction.setBuyer(buyer);
        transaction.setSeller(seller);
        transaction.setStatus(ProductTransactionStatus.PENDING);
        return transaction;
    }

    private User user(String email) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName(email.substring(0, email.indexOf('@')));
        user.setEmail(email);
        user.setStatus(AccountStatus.ACTIVE);
        return user;
    }

    private ConversationParticipant participant(User user) {
        ConversationParticipant participant = new ConversationParticipant();
        participant.setUser(user);
        return participant;
    }
}

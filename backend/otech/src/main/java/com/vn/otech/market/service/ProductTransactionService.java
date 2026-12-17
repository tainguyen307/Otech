package com.vn.otech.market.service;

import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.billing.service.BillingClock;
import com.vn.otech.chat.repository.ConversationParticipantRepository;
import com.vn.otech.chat.repository.ConversationRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Conversation;
import com.vn.otech.entity.ConversationParticipant;
import com.vn.otech.entity.Product;
import com.vn.otech.entity.ProductStatus;
import com.vn.otech.entity.NotificationType;
import com.vn.otech.entity.User;
import com.vn.otech.market.dto.ConversationProductChangeRequestResponse;
import com.vn.otech.market.dto.ProductReviewRequest;
import com.vn.otech.market.dto.ProductReviewEligibilityResponse;
import com.vn.otech.market.dto.ProductReviewsResponse;
import com.vn.otech.market.dto.ProductTransactionResponse;
import com.vn.otech.market.entity.ConversationProductChangeRequest;
import com.vn.otech.market.entity.ConversationProductChangeRequestStatus;
import com.vn.otech.market.entity.ProductReview;
import com.vn.otech.market.entity.ProductTransaction;
import com.vn.otech.market.entity.ProductTransactionStatus;
import com.vn.otech.market.repository.ConversationProductChangeRequestRepository;
import com.vn.otech.market.repository.ProductImageRepository;
import com.vn.otech.market.repository.ProductRepository;
import com.vn.otech.market.repository.ProductReviewRepository;
import com.vn.otech.market.repository.ProductTransactionRepository;
import com.vn.otech.notification.service.NotificationService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ProductTransactionService {
    private final ProductRepository productRepository;
    private final ProductReviewRepository reviewRepository;
    private final ProductTransactionRepository transactionRepository;
    private final ConversationProductChangeRequestRepository productChangeRequestRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final ProductImageRepository productImageRepository;
    private final NotificationService notificationService;
    private final BillingClock billingClock;

    public ProductTransactionService(
            ProductRepository productRepository,
            ProductReviewRepository reviewRepository,
            ProductTransactionRepository transactionRepository,
            ConversationProductChangeRequestRepository productChangeRequestRepository,
            ConversationRepository conversationRepository,
            ConversationParticipantRepository participantRepository,
            UserRepository userRepository,
            ProductImageRepository productImageRepository,
            NotificationService notificationService,
            BillingClock billingClock) {
        this.productRepository = productRepository;
        this.reviewRepository = reviewRepository;
        this.transactionRepository = transactionRepository;
        this.productChangeRequestRepository = productChangeRequestRepository;
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.productImageRepository = productImageRepository;
        this.notificationService = notificationService;
        this.billingClock = billingClock;
    }

    public ProductTransactionResponse getTransaction(String email, UUID conversationId) {
        return getTransactions(email, conversationId).stream().findFirst().orElse(null);
    }

    public List<ProductTransactionResponse> getTransactions(String email, UUID conversationId) {
        User user = findActiveUser(email);
        findConversation(conversationId);
        List<ConversationParticipant> participants = findParticipants(conversationId);
        requireParticipant(participants, user.getId());
        return transactionRepository.findByConversation_IdOrderByCreatedAtDescIdDesc(conversationId).stream()
                .map(transaction -> toResponse(transaction, user))
                .toList();
    }

    public ConversationProductChangeRequestResponse getLatestProductChangeRequest(
            String email, UUID conversationId) {
        User user = findActiveUser(email);
        findConversation(conversationId);
        requireParticipant(findParticipants(conversationId), user.getId());
        return productChangeRequestRepository
                .findFirstByConversation_IdAndStatusOrderByCreatedAtDescIdDesc(
                        conversationId, ConversationProductChangeRequestStatus.PENDING)
                .or(() -> productChangeRequestRepository
                        .findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversationId))
                .map(this::toChangeRequestResponse)
                .orElse(null);
    }

    @Transactional
    public ConversationProductChangeRequestResponse respondToProductChangeRequest(
            String email, UUID conversationId, UUID requestId, boolean approve) {
        User seller = findActiveUser(email);
        Conversation conversation = conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
        requireParticipant(findParticipants(conversationId), seller.getId());
        ConversationProductChangeRequest request = productChangeRequestRepository
                .findByIdAndConversationIdForUpdate(requestId, conversationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product change request not found"));
        if (request.getStatus() != ConversationProductChangeRequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This product change request has already been resolved");
        }
        ProductTransaction currentTransaction = transactionRepository
                .findByConversationIdAndStatusForUpdate(conversationId, ProductTransactionStatus.PENDING)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "There is no active transaction to change"));
        if (!currentTransaction.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the seller can respond to a product change request");
        }
        if (conversation.getProduct() == null
                || !conversation.getProduct().getId().equals(request.getCurrentProduct().getId())
                || !currentTransaction.getProduct().getId().equals(request.getCurrentProduct().getId())
                || !currentTransaction.getProduct().getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The conversation's current product has changed");
        }

        if (approve) {
            Product requestedProduct = productRepository
                    .findWithSellerAndCategoryByIdForUpdate(request.getRequestedProduct().getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
            if (requestedProduct.getStatus() != ProductStatus.SELLING
                    || !requestedProduct.getSeller().getId().equals(seller.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The requested listing is no longer available from this seller");
            }
            currentTransaction.setStatus(ProductTransactionStatus.CANCELLED);
            transactionRepository.saveAndFlush(currentTransaction);
            conversation.setProduct(requestedProduct);
            conversationRepository.saveAndFlush(conversation);
            ProductTransaction nextTransaction = new ProductTransaction();
            nextTransaction.setConversation(conversation);
            nextTransaction.setProduct(requestedProduct);
            nextTransaction.setBuyer(currentTransaction.getBuyer());
            nextTransaction.setSeller(seller);
            nextTransaction.setStatus(ProductTransactionStatus.PENDING);
            transactionRepository.saveAndFlush(nextTransaction);
            request.setStatus(ConversationProductChangeRequestStatus.APPROVED);
        } else {
            request.setStatus(ConversationProductChangeRequestStatus.REJECTED);
        }
        request.setRespondedAt(billingClock.now());
        ConversationProductChangeRequest savedRequest = productChangeRequestRepository.saveAndFlush(request);
        notificationService.create(
                currentTransaction.getBuyer(),
                NotificationType.MESSAGE,
                approve ? "Product change approved" : "Product change declined",
                seller.getFullName() + (approve
                        ? " approved the product change to " + request.getRequestedProduct().getTitle()
                        : " declined the product change. The current product remains "
                                + request.getCurrentProduct().getTitle()),
                conversationId);
        return toChangeRequestResponse(savedRequest);
    }

    @Transactional
    public ProductTransactionResponse confirmTransaction(String email, UUID conversationId) {
        User user = findActiveUser(email);
        Conversation conversation = conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
        List<ConversationParticipant> participants = findParticipants(conversationId);
        requireParticipant(participants, user.getId());
        if (conversation.getProduct() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Transaction confirmation is only available in a product conversation");
        }
        ConversationProductChangeRequest latestRequest = productChangeRequestRepository
                .findFirstByConversation_IdAndStatusOrderByCreatedAtDescIdDesc(
                        conversationId, ConversationProductChangeRequestStatus.PENDING)
                .orElse(null);
        if (latestRequest != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Resolve the pending product change request before confirming this transaction");
        }
        Product product = productRepository.findWithSellerAndCategoryByIdForUpdate(conversation.getProduct().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        User seller = product.getSeller();
        if (participants.size() != 2 || participants.stream().noneMatch(
                participant -> participant.getUser().getId().equals(seller.getId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The conversation does not match the listing's seller");
        }
        User buyer = participants.stream()
                .map(ConversationParticipant::getUser)
                .filter(participant -> !participant.getId().equals(seller.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Could not identify the buyer in this conversation"));
        ProductTransaction transaction = transactionRepository
                .findByConversationIdAndStatusForUpdate(conversationId, ProductTransactionStatus.PENDING)
                .orElse(null);
        if (transaction == null) {
            ProductTransaction latestTransaction = transactionRepository
                    .findFirstByConversation_IdOrderByCreatedAtDescIdDesc(conversationId)
                    .orElse(null);
            if (latestTransaction != null
                    && latestTransaction.getStatus() == ProductTransactionStatus.COMPLETED
                    && latestTransaction.getProduct().getId().equals(product.getId())) {
                return toResponse(latestTransaction, user);
            }
            if (product.getStatus() != ProductStatus.SELLING) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This listing is no longer available");
            }
            transaction = new ProductTransaction();
            transaction.setConversation(conversation);
            transaction.setProduct(product);
            transaction.setBuyer(buyer);
            transaction.setSeller(seller);
            transaction.setStatus(ProductTransactionStatus.PENDING);
        } else if (product.getStatus() != ProductStatus.SELLING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This listing is no longer available");
        } else if (!transaction.getProduct().getId().equals(product.getId())
                || !transaction.getBuyer().getId().equals(buyer.getId())
                || !transaction.getSeller().getId().equals(seller.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The transaction participants no longer match the conversation");
        }

        if (user.getId().equals(buyer.getId())) {
            transaction.setBuyerConfirmed(true);
        } else {
            transaction.setSellerConfirmed(true);
        }
        if (transaction.isBuyerConfirmed() && transaction.isSellerConfirmed()) {
            if (product.getStatus() != ProductStatus.SELLING) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This listing was completed in another transaction");
            }
            transaction.setStatus(ProductTransactionStatus.COMPLETED);
            transaction.setCompletedAt(billingClock.now());
        }
        return toResponse(transactionRepository.saveAndFlush(transaction), user);
    }

    @Transactional
    public ProductTransactionResponse cancelTransaction(String email, UUID conversationId) {
        User user = findActiveUser(email);
        conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
        requireParticipant(findParticipants(conversationId), user.getId());
        ProductTransaction transaction = transactionRepository
                .findByConversationIdAndStatusForUpdate(conversationId, ProductTransactionStatus.PENDING)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "There is no pending transaction to cancel"));
        if (!transaction.getBuyer().getId().equals(user.getId())
                && !transaction.getSeller().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You are not part of this transaction");
        }

        transaction.setStatus(ProductTransactionStatus.CANCELLED);
        ProductTransaction cancelledTransaction = transactionRepository.saveAndFlush(transaction);
        productChangeRequestRepository
                .findFirstByConversation_IdAndStatusOrderByCreatedAtDescIdDesc(
                        conversationId, ConversationProductChangeRequestStatus.PENDING)
                .ifPresent(request -> {
                    request.setStatus(ConversationProductChangeRequestStatus.REPLACED);
                    request.setRespondedAt(billingClock.now());
                    productChangeRequestRepository.saveAndFlush(request);
                });
        return toResponse(cancelledTransaction, user);
    }

    @Transactional
    public ProductReviewsResponse createReview(
            String email, UUID conversationId, ProductReviewRequest request) {
        User reviewer = findActiveUser(email);
        ProductTransaction transaction = transactionRepository
                .findByConversation_IdOrderByCreatedAtDescIdDesc(conversationId).stream()
                .filter(item -> item.getStatus() == ProductTransactionStatus.COMPLETED
                        && item.getBuyer().getId().equals(reviewer.getId())
                        && !reviewRepository.existsByProduct_IdAndReviewer_Id(
                                item.getProduct().getId(), reviewer.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "There is no completed, unreviewed purchase in this conversation"));
        return saveReview(reviewer, transaction, request);
    }

    @Transactional
    public ProductReviewsResponse createReview(
            String email, UUID conversationId, UUID transactionId, ProductReviewRequest request) {
        User reviewer = findActiveUser(email);
        ProductTransaction transaction = transactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
        if (!transaction.getConversation().getId().equals(conversationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found");
        }
        return saveReview(reviewer, transaction, request);
    }

    @Transactional
    public ProductReviewsResponse createProductReview(
            String email, UUID productId, ProductReviewRequest request) {
        User reviewer = findActiveUser(email);
        ProductTransaction transaction = transactionRepository
                .findFirstByProduct_IdAndBuyer_IdAndStatusOrderByCompletedAtDesc(
                        productId, reviewer.getId(), ProductTransactionStatus.COMPLETED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only a buyer with a completed purchase can review this product"));
        return saveReview(reviewer, transaction, request);
    }

    public ProductReviewEligibilityResponse getProductReviewEligibility(String email, UUID productId) {
        User reviewer = findActiveUser(email);
        Product product = productRepository.findWithSellerAndCategoryById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (product.getStatus() == ProductStatus.HIDDEN) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        ProductTransaction transaction = transactionRepository
                .findFirstByProduct_IdAndBuyer_IdAndStatusOrderByCompletedAtDesc(
                        productId, reviewer.getId(), ProductTransactionStatus.COMPLETED)
                .orElse(null);
        boolean alreadyReviewed = reviewRepository.existsByProduct_IdAndReviewer_Id(productId, reviewer.getId());
        return new ProductReviewEligibilityResponse(
                transaction != null && !alreadyReviewed,
                alreadyReviewed,
                transaction == null ? null : transaction.getConversation().getId());
    }

    public ProductReviewsResponse getProductReviews(UUID productId) {
        Product product = productRepository.findWithSellerAndCategoryById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (product.getStatus() == ProductStatus.HIDDEN) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        List<ProductReviewsResponse.Review> reviews =
                reviewRepository.findByProduct_IdOrderByCreatedAtDesc(productId).stream()
                        .map(review -> new ProductReviewsResponse.Review(
                                review.getId(),
                                review.getReviewer().getFullName(),
                                review.getRating(),
                                review.getComment(),
                                review.getCreatedAt()))
                        .toList();
        double averageRating = Math.round(reviewRepository.averageRating(productId) * 10.0) / 10.0;
        return new ProductReviewsResponse(averageRating, reviews.size(), reviews);
    }

    private ProductReviewsResponse saveReview(
            User reviewer, ProductTransaction transaction, ProductReviewRequest request) {
        if (transaction.getStatus() != ProductTransactionStatus.COMPLETED
                || !transaction.getBuyer().getId().equals(reviewer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the buyer can review a completed transaction");
        }
        Product product = productRepository.findWithSellerAndCategoryByIdForUpdate(
                        transaction.getProduct().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (product.getStatus() == ProductStatus.HIDDEN) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        if (reviewRepository.existsByProduct_IdAndReviewer_Id(product.getId(), reviewer.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have already reviewed this product");
        }
        ProductReview review = new ProductReview();
        review.setTransaction(transaction);
        review.setProduct(product);
        review.setReviewer(reviewer);
        review.setRating(request.rating());
        review.setComment(clean(request.comment()));
        reviewRepository.saveAndFlush(review);
        return getProductReviews(product.getId());
    }

    private ProductTransactionResponse toResponse(ProductTransaction transaction, User user) {
        boolean buyer = transaction.getBuyer().getId().equals(user.getId());
        boolean seller = transaction.getSeller().getId().equals(user.getId());
        if (!buyer && !seller) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You are not part of this transaction");
        }
        boolean currentUserConfirmed = buyer ? transaction.isBuyerConfirmed() : transaction.isSellerConfirmed();
        boolean otherPartyConfirmed = buyer ? transaction.isSellerConfirmed() : transaction.isBuyerConfirmed();
        return new ProductTransactionResponse(
                transaction.getId(),
                transaction.getProduct().getId(),
                transaction.getProduct().getTitle(),
                transaction.getStatus(),
                buyer,
                seller,
                currentUserConfirmed,
                otherPartyConfirmed,
                buyer && reviewRepository.existsByProduct_IdAndReviewer_Id(
                        transaction.getProduct().getId(), transaction.getBuyer().getId()),
                transaction.getCompletedAt());
    }

    private ConversationProductChangeRequestResponse toChangeRequestResponse(
            ConversationProductChangeRequest request) {
        Set<UUID> productIds = Set.of(
                request.getCurrentProduct().getId(),
                request.getRequestedProduct().getId());
        Map<UUID, String> imageUrls = productImageRepository
                .findByProductIdInOrderByDisplayOrderAsc(productIds).stream()
                .collect(Collectors.toMap(
                        image -> image.getProduct().getId(),
                        image -> image.getImageUrl(),
                        (first, ignored) -> first));
        Product currentProduct = request.getCurrentProduct();
        Product requestedProduct = request.getRequestedProduct();
        return new ConversationProductChangeRequestResponse(
                request.getId(),
                request.getStatus(),
                new ConversationProductChangeRequestResponse.ProductSummary(
                        currentProduct.getId(), currentProduct.getTitle(), imageUrls.get(currentProduct.getId())),
                new ConversationProductChangeRequestResponse.ProductSummary(
                        requestedProduct.getId(),
                        requestedProduct.getTitle(),
                        imageUrls.get(requestedProduct.getId())),
                request.getRequestedBy().getId(),
                request.getCreatedAt(),
                request.getRespondedAt());
    }

    private Conversation findConversation(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found"));
    }

    private List<ConversationParticipant> findParticipants(UUID conversationId) {
        return participantRepository.findByConversation_IdIn(List.of(conversationId));
    }

    private void requireParticipant(List<ConversationParticipant> participants, UUID userId) {
        if (participants.stream().noneMatch(participant -> participant.getUser().getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You are not a participant in this conversation");
        }
    }

    private User findActiveUser(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your account is not active");
        }
        return user;
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

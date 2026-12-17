package com.vn.otech.chat.controller;

import com.vn.otech.chat.dto.ConversationCreateRequest;
import com.vn.otech.chat.dto.ConversationResponse;
import com.vn.otech.chat.dto.MessagePageResponse;
import com.vn.otech.chat.dto.MessageResponse;
import com.vn.otech.chat.dto.MessageSendRequest;
import com.vn.otech.chat.service.ChatService;
import com.vn.otech.market.dto.ProductReviewRequest;
import com.vn.otech.market.dto.ConversationProductChangeRequestResponse;
import com.vn.otech.market.dto.ProductReviewsResponse;
import com.vn.otech.market.dto.ProductTransactionResponse;
import com.vn.otech.market.service.ProductTransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Validated
@RequestMapping("/api/conversations")
public class ChatController {
    private final ChatService chatService;
    private final ProductTransactionService productTransactionService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatController(
            ChatService chatService,
            ProductTransactionService productTransactionService,
            SimpMessagingTemplate messagingTemplate) {
        this.chatService = chatService;
        this.productTransactionService = productTransactionService;
        this.messagingTemplate = messagingTemplate;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ConversationCreateRequest request) {
        return chatService.createConversation(principal.getUsername(), request);
    }

    @GetMapping
    public List<ConversationResponse> list(@AuthenticationPrincipal UserDetails principal) {
        return chatService.listConversations(principal.getUsername());
    }

    @GetMapping("/{conversationId}/messages")
    public MessagePageResponse messages(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        return chatService.listMessages(principal.getUsername(), conversationId, cursor, limit);
    }

    @PostMapping("/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse send(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @Valid @RequestBody MessageSendRequest request) {
        return chatService.sendMessage(principal.getUsername(), conversationId, request);
    }

    @PostMapping("/{conversationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        chatService.markRead(principal.getUsername(), conversationId);
    }

    @GetMapping("/{conversationId}/transaction")
    public ResponseEntity<ProductTransactionResponse> transaction(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        ProductTransactionResponse transaction =
                productTransactionService.getTransaction(principal.getUsername(), conversationId);
        return transaction == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(transaction);
    }

    @GetMapping("/{conversationId}/transactions")
    public List<ProductTransactionResponse> transactions(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        return productTransactionService.getTransactions(principal.getUsername(), conversationId);
    }

    @GetMapping("/{conversationId}/product-change-request")
    public ResponseEntity<ConversationProductChangeRequestResponse> productChangeRequest(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        ConversationProductChangeRequestResponse request =
                productTransactionService.getLatestProductChangeRequest(principal.getUsername(), conversationId);
        return request == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(request);
    }

    @PostMapping("/{conversationId}/product-change-requests/{requestId}/approve")
    public ConversationProductChangeRequestResponse approveProductChange(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @PathVariable UUID requestId) {
        return productTransactionService.respondToProductChangeRequest(
                principal.getUsername(), conversationId, requestId, true);
    }

    @PostMapping("/{conversationId}/product-change-requests/{requestId}/reject")
    public ConversationProductChangeRequestResponse rejectProductChange(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @PathVariable UUID requestId) {
        return productTransactionService.respondToProductChangeRequest(
                principal.getUsername(), conversationId, requestId, false);
    }

    @PostMapping("/{conversationId}/transaction/confirm")
    public ProductTransactionResponse confirmTransaction(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        return productTransactionService.confirmTransaction(principal.getUsername(), conversationId);
    }

    @PostMapping("/{conversationId}/transaction/cancel")
    public ProductTransactionResponse cancelTransaction(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId) {
        return productTransactionService.cancelTransaction(principal.getUsername(), conversationId);
    }

    @PostMapping("/{conversationId}/product-review")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductReviewsResponse reviewProduct(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @Valid @RequestBody ProductReviewRequest request) {
        return productTransactionService.createReview(principal.getUsername(), conversationId, request);
    }

    @PostMapping("/{conversationId}/transactions/{transactionId}/product-review")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductReviewsResponse reviewTransactionProduct(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID conversationId,
            @PathVariable UUID transactionId,
            @Valid @RequestBody ProductReviewRequest request) {
        return productTransactionService.createReview(
                principal.getUsername(), conversationId, transactionId, request);
    }

    @MessageMapping("/conversations/{conversationId}/messages")
    public void websocketSend(
            @DestinationVariable UUID conversationId,
            @Valid MessageSendRequest request,
            Principal principal) {
        chatService.sendMessage(principal.getName(), conversationId, request);
    }

    @MessageMapping("/conversations/{conversationId}/read")
    public void websocketMarkRead(@DestinationVariable UUID conversationId, Principal principal) {
        chatService.markRead(principal.getName(), conversationId);
    }

    @MessageExceptionHandler({ResponseStatusException.class, AccessDeniedException.class})
    public void websocketError(Exception exception, Principal principal) {
        if (principal == null) {
            return;
        }
        HttpStatus status = exception instanceof ResponseStatusException responseStatusException
                ? HttpStatus.valueOf(responseStatusException.getStatusCode().value())
                : HttpStatus.FORBIDDEN;
        String message = exception instanceof ResponseStatusException responseStatusException
                ? responseStatusException.getReason()
                : "The chat request is not allowed";
        messagingTemplate.convertAndSendToUser(principal.getName(), "/queue/errors",
                new ChatError(status.value(), message == null ? "The chat request failed" : message));
    }

    public record ChatError(int status, String message) {
    }
}

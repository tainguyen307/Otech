package com.vn.otech.market.controller;

import com.vn.otech.market.dto.CategoryResponse;
import com.vn.otech.market.dto.ProductImageUploadResponse;
import com.vn.otech.market.dto.ProductPageResponse;
import com.vn.otech.market.dto.ProductRequest;
import com.vn.otech.market.dto.ProductReviewEligibilityResponse;
import com.vn.otech.market.dto.ProductReviewRequest;
import com.vn.otech.market.dto.ProductResponse;
import com.vn.otech.market.dto.ProductStatusRequest;
import com.vn.otech.market.dto.ProductReviewsResponse;
import com.vn.otech.market.dto.ProductSearchRequest;
import com.vn.otech.market.service.ProductService;
import com.vn.otech.market.service.ProductTransactionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Validated
@RequestMapping("/api")
public class ProductController {
    private final ProductService productService;
    private final ProductTransactionService productTransactionService;

    public ProductController(ProductService productService, ProductTransactionService productTransactionService) {
        this.productService = productService;
        this.productTransactionService = productTransactionService;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return productService.listCategories();
    }

    @GetMapping("/products")
    public ProductPageResponse search(@Valid @ModelAttribute ProductSearchRequest request) {
        if (request.getLimit() == null) {
            request.setLimit(24);
        }
        return productService.search(request.getSearch(), request.getCategoryId(), request.getMinPrice(), request.getMaxPrice(), request.getCondition(), request.getLocation(),
                request.getStatusIncludeSold(), request.getSort(), request.getCursor(), request.getLimit());
    }

    @GetMapping("/products/{productId}")
    public ProductResponse product(@PathVariable UUID productId) {
        return productService.getPublicProduct(productId);
    }

    @GetMapping("/products/featured")
    public List<ProductResponse> featuredProducts(@Valid @ModelAttribute ProductSearchRequest request) {
        if (request.getLimit() == null) {
            request.setLimit(3);
        }
        return productService.listFeatured(request.getSearch(), request.getCategoryId(), request.getMinPrice(), request.getMaxPrice(), request.getCondition(), request.getLocation(),
                request.getStatusIncludeSold(), request.getSort(), request.getCursor(), request.getLimit());
    }

    @GetMapping("/products/{productId}/reviews")
    public ProductReviewsResponse reviews(@PathVariable UUID productId) {
        return productTransactionService.getProductReviews(productId);
    }

    @GetMapping("/products/{productId}/review-eligibility")
    public ProductReviewEligibilityResponse reviewEligibility(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID productId) {
        return productTransactionService.getProductReviewEligibility(principal.getUsername(), productId);
    }

    @PostMapping("/products/{productId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductReviewsResponse reviewProduct(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID productId,
            @Valid @RequestBody ProductReviewRequest request) {
        return productTransactionService.createProductReview(principal.getUsername(), productId, request);
    }

    @GetMapping("/user/products")
    public ProductPageResponse myProducts(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(required = false) @Size(max = 256) String cursor,
            @RequestParam(defaultValue = "24") @Min(1) @Max(48) int limit) {
        return productService.listMyProducts(principal.getUsername(), cursor, limit);
    }

    @PostMapping("/products")
    public ResponseEntity<ProductResponse> create(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody ProductRequest request) {
        ProductResponse product = productService.create(principal.getUsername(), request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @PutMapping("/products/{productId}")
    public ProductResponse update(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID productId,
            @Valid @RequestBody ProductRequest request) {
        return productService.update(principal.getUsername(), productId, request, principal.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).toList());
    }

    @PatchMapping("/products/{productId}/status")
    public ProductResponse updateStatus(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID productId,
            @Valid @RequestBody ProductStatusRequest request) {
        return productService.updateStatus(principal.getUsername(), productId, request, principal.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).toList());
    }

    @DeleteMapping("/products/{productId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserDetails principal,
            @PathVariable UUID productId) {
        productService.hide(principal.getUsername(), productId, principal.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).toList());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/products/images")
    public ResponseEntity<ProductImageUploadResponse> uploadImage(
            @AuthenticationPrincipal UserDetails principal,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.uploadImage(principal.getUsername(), file));
    }
}

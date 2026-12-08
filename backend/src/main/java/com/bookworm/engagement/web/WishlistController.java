package com.bookworm.engagement.web;

import com.bookworm.contract.api.WishlistApi;
import com.bookworm.contract.model.BookPage;
import com.bookworm.engagement.wishlist.WishlistService;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WishlistController implements WishlistApi {

    private final WishlistService wishlist;

    public WishlistController(WishlistService wishlist) {
        this.wishlist = wishlist;
    }

    @Override
    public ResponseEntity<Void> addBookToWishlist(UUID bookId) {
        wishlist.add(requireCurrentMemberId(), bookId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<BookPage> listMemberWishlist(Integer page, Integer size) {
        return ResponseEntity.ok(wishlist.list(requireCurrentMemberId(), page, size));
    }

    @Override
    public ResponseEntity<Void> removeBookFromWishlist(UUID bookId) {
        wishlist.remove(requireCurrentMemberId(), bookId);
        return ResponseEntity.noContent().build();
    }

    private static UUID requireCurrentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof MemberPrincipal principal) {
            return principal.memberId();
        }
        throw new AccessDeniedException("An authenticated member is required");
    }
}

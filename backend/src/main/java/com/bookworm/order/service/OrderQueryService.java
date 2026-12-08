package com.bookworm.order.service;

import com.bookworm.contract.model.OrderPage;
import com.bookworm.order.persistence.OrderRepository;
import com.bookworm.order.mapping.OrderResponseMapper;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceNotFoundException;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OrderRepository orders;
    private final OrderResponseMapper responses;

    public OrderQueryService(OrderRepository orders, OrderResponseMapper responses) {
        this.orders = orders;
        this.responses = responses;
    }

    @Transactional(readOnly = true)
    public OrderPage list(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new RequestValidationException();
        }
        UUID memberId = currentMemberId();
        var pageable = PageRequest.of(page, size);
        var result = orders.findByMemberIdOrderByPlacedAtDescIdDesc(memberId, pageable).stream()
                .map(responses::toContract)
                .toList();
        return new OrderPage(result, page, size, orders.countByMemberId(memberId));
    }

    @Transactional(readOnly = true)
    public com.bookworm.contract.model.Order get(UUID orderId) {
        UUID memberId = currentMemberId();
        return orders.findByIdAndMemberId(orderId, memberId)
                .map(responses::toContract)
                .orElseThrow(ResourceNotFoundException::new);
    }

    private static UUID currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("An authenticated member is required");
        }
        if (authentication.getPrincipal() instanceof MemberPrincipal principal) {
            return principal.memberId();
        }
        throw new AccessDeniedException("The authenticated principal is not a member");
    }
}

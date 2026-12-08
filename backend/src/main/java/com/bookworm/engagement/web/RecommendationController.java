package com.bookworm.engagement.web;

import com.bookworm.contract.api.RecommendationsApi;
import com.bookworm.contract.model.RecommendationList;
import com.bookworm.engagement.recommendation.RecommendationService;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RecommendationController implements RecommendationsApi {

    private final RecommendationService recommendations;

    public RecommendationController(RecommendationService recommendations) {
        this.recommendations = recommendations;
    }

    @Override
    public ResponseEntity<RecommendationList> listMemberRecommendations(Integer limit) {
        return ResponseEntity.ok(recommendations.recommend(currentMemberId(), limit));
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

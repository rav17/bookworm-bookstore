package com.bookworm.engagement.web;

import com.bookworm.contract.api.WriterFollowsApi;
import com.bookworm.contract.model.WriterSummaryPage;
import com.bookworm.engagement.writer.WriterFollowService;
import com.bookworm.platform.security.MemberPrincipal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WriterFollowController implements WriterFollowsApi {

    private final WriterFollowService writerFollows;

    public WriterFollowController(WriterFollowService writerFollows) {
        this.writerFollows = writerFollows;
    }

    @Override
    public ResponseEntity<Void> followWriter(UUID writerId) {
        writerFollows.follow(requireCurrentMemberId(), writerId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<WriterSummaryPage> listFollowedWriters(Integer page, Integer size) {
        return ResponseEntity.ok(writerFollows.list(requireCurrentMemberId(), page, size));
    }

    @Override
    public ResponseEntity<Void> unfollowWriter(UUID writerId) {
        writerFollows.unfollow(requireCurrentMemberId(), writerId);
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

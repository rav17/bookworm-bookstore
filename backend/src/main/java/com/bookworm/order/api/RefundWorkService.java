package com.bookworm.order.api;

import java.util.List;
import java.util.UUID;

public interface RefundWorkService {

    List<RefundWorkItem> findPending(int limit);

    void recordOutcome(UUID workId, RefundWorkOutcome outcome, String safeOutcomeCode);
}

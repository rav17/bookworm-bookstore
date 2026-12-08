package com.bookworm.order.service;

import com.bookworm.order.api.RefundWorkItem;
import com.bookworm.order.api.RefundWorkOutcome;
import com.bookworm.order.api.RefundWorkService;
import com.bookworm.order.api.RefundWorkSourceType;
import com.bookworm.order.model.CancellationRequest;
import com.bookworm.order.model.OrderRefundWork;
import com.bookworm.order.model.OrderRefundStatus;
import com.bookworm.order.model.ReturnRequest;
import com.bookworm.order.persistence.CancellationRequestRepository;
import com.bookworm.order.persistence.OrderRefundWorkRepository;
import com.bookworm.order.persistence.ReturnRequestRepository;
import com.bookworm.platform.error.RequestValidationException;
import com.bookworm.platform.error.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundWorkTransactionService implements RefundWorkService {

    private static final List<RefundWorkOutcome> PENDING_OUTCOMES =
            List.of(RefundWorkOutcome.PENDING, RefundWorkOutcome.PROCESSING, RefundWorkOutcome.UNKNOWN);

    private final OrderRefundWorkRepository workItems;
    private final CancellationRequestRepository cancellations;
    private final ReturnRequestRepository returns;
    private final Clock clock;

    public RefundWorkTransactionService(
            OrderRefundWorkRepository workItems,
            CancellationRequestRepository cancellations,
            ReturnRequestRepository returns,
            Clock clock) {
        this.workItems = workItems;
        this.cancellations = cancellations;
        this.returns = returns;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefundWorkItem> findPending(int limit) {
        if (limit < 1 || limit > 500) {
            throw new RequestValidationException();
        }
        return workItems.findPending(PENDING_OUTCOMES, PageRequest.of(0, limit)).stream()
                .map(RefundWorkTransactionService::toItem)
                .toList();
    }

    @Override
    @Transactional
    public void recordOutcome(UUID workId, RefundWorkOutcome outcome, String safeOutcomeCode) {
        if (workId == null
                || outcome == null
                || safeOutcomeCode == null
                || !safeOutcomeCode.matches("[A-Z0-9_]{1,64}")) {
            throw new RequestValidationException();
        }
        OrderRefundWork work = workItems.findForUpdateById(workId).orElseThrow(ResourceNotFoundException::new);
        work.recordOutcome(outcome, safeOutcomeCode, clock.instant());
        if (work.sourceType() == RefundWorkSourceType.CANCELLATION) {
            CancellationRequest cancellation =
                    cancellations.findForUpdateById(work.sourceId()).orElseThrow(ResourceNotFoundException::new);
            cancellation.recordRefundStatus(OrderRefundStatus.valueOf(outcome.name()));
        } else {
            ReturnRequest request = returns.findForUpdateById(work.sourceId()).orElseThrow(ResourceNotFoundException::new);
            request.recordRefundOutcome(OrderRefundStatus.valueOf(outcome.name()));
        }
    }

    private static RefundWorkItem toItem(OrderRefundWork work) {
        return new RefundWorkItem(
                work.id(),
                work.orderId(),
                work.sourceId(),
                work.sourceType(),
                work.amount(),
                work.currencyCode(),
                work.status());
    }
}

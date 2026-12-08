package com.bookworm.order.persistence;

import com.bookworm.order.api.RefundWorkOutcome;
import com.bookworm.order.model.OrderRefundWork;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRefundWorkRepository extends JpaRepository<OrderRefundWork, UUID> {

    @Query("""
            select work
            from OrderRefundWork work
            where work.status in :statuses
            order by work.updatedAt, work.id
            """)
    List<OrderRefundWork> findPending(
            @Param("statuses") List<RefundWorkOutcome> statuses, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select work from OrderRefundWork work where work.id = :workId")
    Optional<OrderRefundWork> findForUpdateById(@Param("workId") UUID workId);
}

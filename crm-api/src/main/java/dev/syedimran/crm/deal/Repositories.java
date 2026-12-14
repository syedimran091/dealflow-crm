package dev.syedimran.crm.deal;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface DealRepository extends JpaRepository<Deal, Long> {

	List<Deal> findByStageOrderByUpdatedAtDesc(Stage stage);

	List<Deal> findByOwnerUidOrderByUpdatedAtDesc(String ownerUid);

	List<Deal> findAllByOrderByUpdatedAtDesc();

	interface StageTotal {
		Stage getStage();
		long getCount();
		BigDecimal getTotal();
	}

	@Query("select d.stage as stage, count(d) as count, coalesce(sum(d.amountInr), 0) as total from Deal d group by d.stage")
	List<StageTotal> totalsByStage();
}

interface DealEventRepository extends JpaRepository<DealEvent, Long> {

	List<DealEvent> findByDealIdOrderByOccurredAtAsc(Long dealId);
}

package dev.syedimran.crm.deal;

import dev.syedimran.crm.notify.Notifier;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class DealService {

	public static final String TOPIC = "/topic/deals";

	private final DealRepository deals;
	private final DealEventRepository events;
	private final SimpMessagingTemplate broker;
	private final Notifier notifier;

	DealService(DealRepository deals, DealEventRepository events, SimpMessagingTemplate broker, Notifier notifier) {
		this.deals = deals;
		this.events = events;
		this.broker = broker;
		this.notifier = notifier;
	}

	public record DealChanged(long id, String title, String company, BigDecimal amountInr, Stage stage, long version,
			String actorUid) {
		static DealChanged of(Deal d, String actor) {
			return new DealChanged(d.getId(), d.getTitle(), d.getCompany(), d.getAmountInr(), d.getStage(),
					d.getVersion(), actor);
		}
	}

	public record StageSummary(Stage stage, long count, BigDecimal totalInr) {
	}

	@Transactional(readOnly = true)
	public List<Deal> list(Stage stage, String ownerUid) {
		if (stage != null) return deals.findByStageOrderByUpdatedAtDesc(stage);
		if (ownerUid != null) return deals.findByOwnerUidOrderByUpdatedAtDesc(ownerUid);
		return deals.findAllByOrderByUpdatedAtDesc();
	}

	@Transactional(readOnly = true)
	public Deal get(long id) {
		return deals.findById(id).orElseThrow(() -> new DealNotFoundException(id));
	}

	@Transactional(readOnly = true)
	public List<DealEvent> history(long dealId) {
		return events.findByDealIdOrderByOccurredAtAsc(dealId);
	}

	@Transactional
	@CacheEvict(cacheNames = "pipeline", allEntries = true)
	public Deal create(String title, String company, BigDecimal amountInr, String actorUid) {
		if (amountInr.signum() <= 0) throw new IllegalArgumentException("amountInr must be positive");
		Deal d = deals.save(new Deal(title.strip(), company.strip(), amountInr, actorUid));
		events.save(new DealEvent(d.getId(), null, d.getStage(), actorUid));
		afterCommit(() -> broker.convertAndSend(TOPIC, DealChanged.of(d, actorUid)));
		return d;
	}

	/**
	 * Move a deal. The caller passes the version they last saw; if someone else moved
	 * the card in between we refuse instead of overwriting their change.
	 */
	@Transactional
	@CacheEvict(cacheNames = "pipeline", allEntries = true)
	public Deal move(long id, Stage target, long expectedVersion, String actorUid) {
		Deal d = get(id);
		if (!d.getOwnerUid().equals(actorUid)) throw new NotOwnerException(id);
		if (d.getVersion() != expectedVersion) throw new StaleDealException(id, expectedVersion, d.getVersion());

		Stage from = d.getStage();
		d.moveTo(target);
		deals.saveAndFlush(d); // bumps @Version now so the event carries the new version
		events.save(new DealEvent(id, from, target, actorUid));

		afterCommit(() -> {
			broker.convertAndSend(TOPIC, DealChanged.of(d, actorUid));
			if (target == Stage.WON) notifier.dealWon(d);
		});
		return d;
	}

	@Transactional(readOnly = true)
	@Cacheable("pipeline")
	public List<StageSummary> pipeline() {
		Map<Stage, StageSummary> byStage = new EnumMap<>(Stage.class);
		for (Stage s : Stage.values()) byStage.put(s, new StageSummary(s, 0, BigDecimal.ZERO));
		for (var row : deals.totalsByStage()) {
			byStage.put(row.getStage(), new StageSummary(row.getStage(), row.getCount(), row.getTotal()));
		}
		return List.copyOf(byStage.values());
	}

	/** Side effects (WebSocket push, FCM) only after the DB commit succeeds. */
	private static void afterCommit(Runnable r) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					r.run();
				}
			});
		} else {
			r.run();
		}
	}
}

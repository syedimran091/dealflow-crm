package dev.syedimran.crm.deal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

/** Append-only history of stage moves. The reporting service reads this table. */
@Entity
@Table(name = "deal_events")
public class DealEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "deal_id", nullable = false)
	private Long dealId;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_stage", length = 16)
	private Stage fromStage;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_stage", nullable = false, length = 16)
	private Stage toStage;

	@Column(name = "actor_uid", nullable = false)
	private String actorUid;

	@Column(name = "occurred_at", nullable = false)
	private OffsetDateTime occurredAt = OffsetDateTime.now();

	protected DealEvent() {
	}

	public DealEvent(Long dealId, Stage fromStage, Stage toStage, String actorUid) {
		this.dealId = dealId;
		this.fromStage = fromStage;
		this.toStage = toStage;
		this.actorUid = actorUid;
	}

	public Long getId() { return id; }
	public Long getDealId() { return dealId; }
	public Stage getFromStage() { return fromStage; }
	public Stage getToStage() { return toStage; }
	public String getActorUid() { return actorUid; }
	public OffsetDateTime getOccurredAt() { return occurredAt; }
}

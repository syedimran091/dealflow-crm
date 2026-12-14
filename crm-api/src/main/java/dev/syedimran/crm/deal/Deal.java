package dev.syedimran.crm.deal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "deals")
public class Deal {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String title;

	@Column(nullable = false)
	private String company;

	@Column(name = "amount_inr", nullable = false, precision = 14, scale = 2)
	private BigDecimal amountInr;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private Stage stage = Stage.LEAD;

	@Column(name = "owner_uid", nullable = false)
	private String ownerUid;

	@Column(name = "updated_at", nullable = false)
	private OffsetDateTime updatedAt = OffsetDateTime.now();

	/** Optimistic lock: two people dragging the same card can't silently overwrite each other. */
	@Version
	private long version;

	protected Deal() {
	}

	public Deal(String title, String company, BigDecimal amountInr, String ownerUid) {
		this.title = title;
		this.company = company;
		this.amountInr = amountInr;
		this.ownerUid = ownerUid;
	}

	void moveTo(Stage target) {
		if (!stage.canMoveTo(target)) {
			throw new IllegalStageMoveException(stage, target);
		}
		this.stage = target;
		this.updatedAt = OffsetDateTime.now();
	}

	public Long getId() { return id; }
	public String getTitle() { return title; }
	public String getCompany() { return company; }
	public BigDecimal getAmountInr() { return amountInr; }
	public Stage getStage() { return stage; }
	public String getOwnerUid() { return ownerUid; }
	public OffsetDateTime getUpdatedAt() { return updatedAt; }
	public long getVersion() { return version; }
}

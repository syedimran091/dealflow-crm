package dev.syedimran.crm.deal;

import java.util.EnumSet;
import java.util.Set;

/**
 * Pipeline stages and which moves are allowed. WON and LOST are terminal; a deal
 * can be marked LOST from anywhere but can only be WON from PROPOSAL, so nobody
 * closes a deal that never had a proposal sent.
 */
public enum Stage {
	LEAD, QUALIFIED, PROPOSAL, WON, LOST;

	public Set<Stage> next() {
		return switch (this) {
			case LEAD -> EnumSet.of(QUALIFIED, LOST);
			case QUALIFIED -> EnumSet.of(LEAD, PROPOSAL, LOST);
			case PROPOSAL -> EnumSet.of(QUALIFIED, WON, LOST);
			case WON, LOST -> EnumSet.noneOf(Stage.class);
		};
	}

	public boolean canMoveTo(Stage target) {
		return next().contains(target);
	}

	public boolean isClosed() {
		return this == WON || this == LOST;
	}
}

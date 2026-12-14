package dev.syedimran.crm.deal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class StageTest {

	@Test
	void wonOnlyFromProposal() {
		assertThat(Stage.PROPOSAL.canMoveTo(Stage.WON)).isTrue();
		assertThat(Stage.LEAD.canMoveTo(Stage.WON)).isFalse();
		assertThat(Stage.QUALIFIED.canMoveTo(Stage.WON)).isFalse();
	}

	@Test
	void closedStagesAreTerminal() {
		assertThat(Stage.WON.next()).isEmpty();
		assertThat(Stage.LOST.next()).isEmpty();
	}

	@Test
	void anyOpenStageCanBeLost() {
		for (Stage s : new Stage[] { Stage.LEAD, Stage.QUALIFIED, Stage.PROPOSAL }) {
			assertThat(s.canMoveTo(Stage.LOST)).as(s.name()).isTrue();
		}
	}

	@Test
	void dealRejectsIllegalMove() {
		Deal d = new Deal("Pilot", "Acme", BigDecimal.TEN, "u1");
		assertThatThrownBy(() -> d.moveTo(Stage.WON)).isInstanceOf(IllegalStageMoveException.class)
			.hasMessageContaining("LEAD to WON");
	}
}

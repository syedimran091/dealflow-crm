package dev.syedimran.crm.deal;

import dev.syedimran.crm.auth.AuthInterceptor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

@Controller
@Validated
class DealGraphQlController {

	private final DealService service;

	DealGraphQlController(DealService service) {
		this.service = service;
	}

	record NewDeal(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 200) String company,
			@Positive BigDecimal amountInr) {
	}

	@QueryMapping
	List<Deal> deals(@Argument Stage stage, @Argument Boolean mine,
			@ContextValue(AuthInterceptor.UID) String uid) {
		return service.list(stage, Boolean.TRUE.equals(mine) ? uid : null);
	}

	@QueryMapping
	Deal deal(@Argument long id) {
		return service.get(id);
	}

	@QueryMapping
	List<DealService.StageSummary> pipeline() {
		return service.pipeline();
	}

	@MutationMapping
	Deal createDeal(@Argument @Valid NewDeal input, @ContextValue(AuthInterceptor.UID) String uid) {
		return service.create(input.title(), input.company(), input.amountInr(), uid);
	}

	@MutationMapping
	Deal moveDeal(@Argument long id, @Argument Stage to, @Argument long expectedVersion,
			@ContextValue(AuthInterceptor.UID) String uid) {
		return service.move(id, to, expectedVersion, uid);
	}

	@SchemaMapping(typeName = "Deal")
	List<DealEvent> history(Deal deal) {
		return service.history(deal.getId());
	}

	@SchemaMapping(typeName = "Deal")
	List<Stage> allowedMoves(Deal deal) {
		return deal.getStage().next().stream().toList();
	}
}

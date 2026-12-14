package dev.syedimran.crm.deal;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

/** Turns domain exceptions into GraphQL errors with a stable `code` the UI can switch on. */
@Component
class GraphQlErrors extends DataFetcherExceptionResolverAdapter {

	@Override
	protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
		record Mapped(ErrorType type, String code) {
		}
		Mapped m = switch (ex) {
			case DealNotFoundException e -> new Mapped(ErrorType.NOT_FOUND, "DEAL_NOT_FOUND");
			case IllegalStageMoveException e -> new Mapped(ErrorType.BAD_REQUEST, "ILLEGAL_MOVE");
			case StaleDealException e -> new Mapped(ErrorType.BAD_REQUEST, "STALE_VERSION");
			case NotOwnerException e -> new Mapped(ErrorType.FORBIDDEN, "NOT_OWNER");
			case IllegalArgumentException e -> new Mapped(ErrorType.BAD_REQUEST, "INVALID_INPUT");
			case ConstraintViolationException e -> new Mapped(ErrorType.BAD_REQUEST, "INVALID_INPUT");
			default -> null;
		};
		if (m == null) return null; // let Spring GraphQL hide unexpected errors as INTERNAL_ERROR
		return GraphqlErrorBuilder.newError(env)
			.errorType(m.type())
			.message(ex.getMessage())
			.extensions(Map.of("code", m.code()))
			.build();
	}
}

package dev.syedimran.crm.auth;

import java.util.Map;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Copies the uid that {@link AuthFilter} verified into the GraphQL context, where
 * controllers read it with {@code @ContextValue(AuthInterceptor.UID)}. Requests
 * without a valid token never get this far: the filter answers 401 before any
 * query or mutation runs.
 */
@Component
public class AuthInterceptor implements WebGraphQlInterceptor {

	public static final String UID = "uid";

	@Override
	public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
		Object uid = request.getAttributes().get(AuthFilter.UID_ATTR);
		if (uid instanceof String s) {
			request.configureExecutionInput((input, builder) -> builder.graphQLContext(Map.of(UID, s)).build());
		}
		return chain.next(request);
	}
}

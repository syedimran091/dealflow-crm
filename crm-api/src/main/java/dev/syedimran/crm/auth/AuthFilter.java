package dev.syedimran.crm.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Guards /graphql. A missing or invalid Firebase ID token gets a 401 here, before
 * the request reaches GraphQL, so no resolver or mutation ever runs for it.
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

	public static final String UID_ATTR = AuthFilter.class.getName() + ".uid";

	private final TokenVerifier verifier;

	AuthFilter(TokenVerifier verifier) {
		this.verifier = verifier;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith("/graphql");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
			throws ServletException, IOException {
		Optional<String> uid = bearer(req.getHeader(HttpHeaders.AUTHORIZATION)).flatMap(verifier::verify);
		if (uid.isEmpty()) {
			res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			res.setContentType(MediaType.APPLICATION_JSON_VALUE);
			res.getWriter().write("{\"errors\":[{\"message\":\"Missing or invalid token\",\"extensions\":{\"code\":\"UNAUTHENTICATED\"}}]}");
			return;
		}
		req.setAttribute(UID_ATTR, uid.get());
		chain.doFilter(req, res);
	}

	static Optional<String> bearer(String header) {
		return header != null && header.regionMatches(true, 0, "Bearer ", 0, 7)
				? Optional.of(header.substring(7).trim()).filter(t -> !t.isEmpty())
				: Optional.empty();
	}
}

package dev.syedimran.crm.auth;

import java.util.Optional;

/** Turns a bearer token into a user id, or empty if the token is bad. */
public interface TokenVerifier {
	Optional<String> verify(String token);
}

package dev.syedimran.crm.auth;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AuthConfig {

	private static final Logger log = LoggerFactory.getLogger(AuthConfig.class);

	/**
	 * Production: Firebase ID tokens from the web/mobile app. Uses the service
	 * account at GOOGLE_APPLICATION_CREDENTIALS (or the file in crm.firebase.credentials).
	 */
	@Bean
	@ConditionalOnProperty(name = "crm.auth.mode", havingValue = "firebase", matchIfMissing = true)
	FirebaseApp firebaseApp(@Value("${crm.firebase.credentials:}") String credentialsPath) throws IOException {
		if (!FirebaseApp.getApps().isEmpty()) return FirebaseApp.getInstance();
		GoogleCredentials creds = credentialsPath.isBlank() ? GoogleCredentials.getApplicationDefault()
				: GoogleCredentials.fromStream(new FileInputStream(credentialsPath));
		return FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(creds).build());
	}

	@Bean
	@ConditionalOnProperty(name = "crm.auth.mode", havingValue = "firebase", matchIfMissing = true)
	TokenVerifier firebaseVerifier(FirebaseApp app) {
		FirebaseAuth auth = FirebaseAuth.getInstance(app);
		return token -> {
			try {
				return Optional.of(auth.verifyIdToken(token, true).getUid()); // true = also check revocation
			} catch (FirebaseAuthException | IllegalArgumentException e) {
				log.debug("rejected token: {}", e.getMessage());
				return Optional.empty();
			}
		};
	}

	/** Local dev and tests: "dev:<uid>" is accepted as a token for <uid>. Never enable in prod. */
	@Bean
	@ConditionalOnProperty(name = "crm.auth.mode", havingValue = "dev")
	TokenVerifier devVerifier() {
		log.warn("DEV auth mode: tokens are not verified");
		return token -> token.startsWith("dev:") && token.length() > 4 ? Optional.of(token.substring(4))
				: Optional.empty();
	}
}

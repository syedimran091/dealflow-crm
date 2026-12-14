package dev.syedimran.crm.notify;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import java.text.NumberFormat;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class NotifyConfig {

	private static final Logger log = LoggerFactory.getLogger(NotifyConfig.class);
	private static final NumberFormat INR = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));

	/** Push "deal won" to everyone subscribed to the `deals-won` FCM topic (the sales team's phones). */
	@Bean
	@ConditionalOnProperty(name = "crm.auth.mode", havingValue = "firebase", matchIfMissing = true)
	Notifier fcmNotifier(FirebaseApp app) {
		FirebaseMessaging fcm = FirebaseMessaging.getInstance(app);
		return deal -> {
			Message msg = Message.builder()
				.setTopic("deals-won")
				.setNotification(Notification.builder()
					.setTitle("Deal won: " + deal.getCompany())
					.setBody(deal.getTitle() + " · " + INR.format(deal.getAmountInr()))
					.build())
				.putData("dealId", String.valueOf(deal.getId()))
				.build();
			try {
				fcm.send(msg);
			} catch (FirebaseMessagingException e) {
				log.warn("FCM push failed for deal {}: {}", deal.getId(), e.getMessage()); // never fail the move
			}
		};
	}

	@Bean
	@ConditionalOnProperty(name = "crm.auth.mode", havingValue = "dev")
	Notifier logNotifier() {
		return deal -> log.info("deal won: {} {} ({})", deal.getId(), deal.getCompany(), deal.getAmountInr());
	}
}

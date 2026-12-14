package dev.syedimran.crm.deal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.syedimran.crm.notify.Notifier;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:h2:mem:crm;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa", "spring.datasource.password=", "spring.cache.type=simple",
		"crm.auth.mode=dev" })
class DealFlowIntegrationTest {

	static final List<Deal> WON = new CopyOnWriteArrayList<>();

	@TestConfiguration
	static class RecordingNotifier {
		@Bean
		@Primary
		Notifier recordingNotifier() {
			return WON::add;
		}
	}

	@LocalServerPort
	int port;

	final HttpClient http = HttpClient.newHttpClient();
	final JsonMapper json = JsonMapper.builder().build();

	HttpResponse<String> post(String token, String query, Map<String, Object> vars) throws Exception {
		var body = json.writeValueAsString(Map.of("query", query, "variables", vars));
		var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/graphql"))
			.header("Content-Type", "application/json");
		if (token != null) req.header("Authorization", "Bearer " + token);
		return http.send(req.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
				HttpResponse.BodyHandlers.ofString());
	}

	JsonNode gql(String uid, String query, Map<String, Object> vars) throws Exception {
		var res = post("dev:" + uid, query, vars);
		assertThat(res.statusCode()).isEqualTo(200);
		return json.readTree(res.body());
	}

	static final String CREATE = """
			mutation($in: NewDeal!) { createDeal(input: $in) { id stage version allowedMoves } }""";
	static final String MOVE = """
			mutation($id: ID!, $to: Stage!, $v: Int!) { moveDeal(id: $id, to: $to, expectedVersion: $v) { stage version } }""";

	long create(String uid, String title, double amount) throws Exception {
		JsonNode d = gql(uid, CREATE, Map.of("in", Map.of("title", title, "company", "Kirana AI", "amountInr", amount)))
			.at("/data/createDeal");
		assertThat(d.get("stage").asString()).isEqualTo("LEAD");
		return d.get("id").asLong();
	}

	JsonNode move(String uid, long id, String to, long version) throws Exception {
		return gql(uid, MOVE, Map.of("id", id, "to", to, "v", version));
	}

	@Test
	void rejectsRequestsWithoutAValidToken() throws Exception {
		assertThat(post(null, "{ deals { id } }", Map.of()).statusCode()).isEqualTo(401);
		assertThat(post("garbage", "{ deals { id } }", Map.of()).statusCode()).isEqualTo(401);
		// a mutation with a bad token must not create anything
		post("bad", CREATE, Map.of("in", Map.of("title", "x", "company", "y", "amountInr", 1)));
		assertThat(gql("priya", "{ deals { title } }", Map.of()).at("/data/deals").toString()).doesNotContain("\"x\"");
	}

	@Test
	void fullPipelineWithHistoryAndPushOnWin() throws Exception {
		long id = create("priya", "Annual Growth plan", 59988);
		assertThat(move("priya", id, "QUALIFIED", 0).at("/data/moveDeal/version").asLong()).isEqualTo(1);
		move("priya", id, "PROPOSAL", 1);
		JsonNode won = move("priya", id, "WON", 2).at("/data/moveDeal");
		assertThat(won.get("stage").asString()).isEqualTo("WON");

		JsonNode history = gql("priya", "query($id: ID!) { deal(id: $id) { history { fromStage toStage actorUid } } }",
				Map.of("id", id)).at("/data/deal/history");
		assertThat(history).hasSize(4);
		assertThat(history.get(3).get("toStage").asString()).isEqualTo("WON");
		assertThat(WON).anyMatch(d -> d.getId() == id);
	}

	@Test
	void businessRulesComeBackAsTypedErrors() throws Exception {
		long id = create("arjun", "Pilot", 25000);

		JsonNode illegal = move("arjun", id, "WON", 0);
		assertThat(illegal.at("/errors/0/extensions/code").asString()).isEqualTo("ILLEGAL_MOVE");

		move("arjun", id, "QUALIFIED", 0);
		JsonNode stale = move("arjun", id, "PROPOSAL", 0); // someone moved it since we loaded version 0
		assertThat(stale.at("/errors/0/extensions/code").asString()).isEqualTo("STALE_VERSION");

		JsonNode notOwner = move("someone-else", id, "PROPOSAL", 1);
		assertThat(notOwner.at("/errors/0/extensions/code").asString()).isEqualTo("NOT_OWNER");

		JsonNode badInput = gql("arjun", CREATE, Map.of("in", Map.of("title", "", "company", "x", "amountInr", -5)));
		assertThat(badInput.at("/errors/0/extensions/code").asString()).isEqualTo("INVALID_INPUT");
	}

	@Test
	void pipelineTotalsAndCacheEviction() throws Exception {
		String q = "{ pipeline { stage count totalInr } }";
		double before = gql("meera", q, Map.of()).at("/data/pipeline/0/totalInr").asDouble(); // LEAD row
		create("meera", "Seats top-up", 10000);
		double after = gql("meera", q, Map.of()).at("/data/pipeline/0/totalInr").asDouble();
		assertThat(after - before).isEqualTo(10000.0); // cache was evicted by the create
	}

	@Test
	void stompSubscribersSeeMovesLive() throws Exception {
		var stomp = new WebSocketStompClient(new StandardWebSocketClient());
		stomp.setMessageConverter(new JacksonJsonMessageConverter());
		StompSession session = stomp
			.connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() {
			})
			.get(5, TimeUnit.SECONDS);

		BlockingQueue<Map<String, Object>> events = new LinkedBlockingQueue<>();
		session.subscribe(DealService.TOPIC, new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return Map.class;
			}

			@Override
			@SuppressWarnings("unchecked")
			public void handleFrame(StompHeaders headers, Object payload) {
				events.add((Map<String, Object>) payload);
			}
		});
		Thread.sleep(300); // let the SUBSCRIBE frame land

		long id = create("kiran", "Live board demo", 4999);
		move("kiran", id, "QUALIFIED", 0);

		Map<String, Object> created = events.poll(5, TimeUnit.SECONDS);
		Map<String, Object> moved = events.poll(5, TimeUnit.SECONDS);
		assertThat(created).containsEntry("stage", "LEAD").containsEntry("actorUid", "kiran");
		assertThat(moved).containsEntry("stage", "QUALIFIED");
		assertThat(((Number) moved.get("id")).longValue()).isEqualTo(id);
		session.disconnect();
	}
}

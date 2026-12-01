package com.andesstay.audit.config;

import com.andesstay.audit.event.ReservationEvent;
import com.andesstay.audit.repository.AuditEventRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
		"spring.kafka.listener.auto-startup=true",
		"audit.kafka.retry.interval-ms=10",
		"audit.kafka.retry.max-retries=1"
})
@EmbeddedKafka(
		partitions = 3,
		topics = {"reservations.events", "reservations.events.DLT"},
		bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class KafkaConsumerResilienceTest {

	private static final String EVENTS_TOPIC = "reservations.events";
	private static final String DLT_TOPIC = "reservations.events.DLT";

	@Autowired
	private EmbeddedKafkaBroker embeddedKafka;

	@Autowired
	private KafkaTemplate<Object, Object> dltKafkaTemplate;

	@Autowired
	private AuditEventRepository auditEventRepository;

	@Test
	void enviaEventosCorruptosYFallidosAlDltYContinuaConsumiendoLaParticion() throws Exception {
		byte[] corruptPayload = "{not-json".getBytes(StandardCharsets.UTF_8);
		ReservationEvent failedEvent = event("evt-processing-failure", null);
		ReservationEvent validEvent = event("evt-after-failures", "test@andesstay.local");

		try (Consumer<String, byte[]> dltConsumer = createDltConsumer()) {
			embeddedKafka.consumeFromAnEmbeddedTopic(dltConsumer, false, DLT_TOPIC);
			dltKafkaTemplate.send(EVENTS_TOPIC, 0, "reservation-7", corruptPayload)
					.get(10, TimeUnit.SECONDS);
			dltKafkaTemplate.send(EVENTS_TOPIC, 0, "reservation-7", failedEvent)
					.get(10, TimeUnit.SECONDS);
			dltKafkaTemplate.send(EVENTS_TOPIC, 0, "reservation-7", validEvent)
					.get(10, TimeUnit.SECONDS);

			var deadLetters = KafkaTestUtils.getRecords(dltConsumer, Duration.ofSeconds(15), 2);
			assertThat(deadLetters.count()).isGreaterThanOrEqualTo(2);
			List<String> dltValues = new ArrayList<>();
			for (ConsumerRecord<String, byte[]> record : deadLetters.records(DLT_TOPIC)) {
				dltValues.add(new String(record.value(), StandardCharsets.UTF_8));
			}
			assertThat(dltValues).anySatisfy(value ->
					assertThat(value).isEqualTo("{not-json"));
			assertThat(dltValues).anySatisfy(value ->
					assertThat(value).contains("evt-processing-failure"));

			Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
					assertThat(auditEventRepository.existsByEventId("evt-after-failures")).isTrue());
		}
	}

	private Consumer<String, byte[]> createDltConsumer() {
		Map<String, Object> consumerProperties = KafkaTestUtils.consumerProps(
				"resilience-dlt-check", "false", embeddedKafka);
		consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
		return new DefaultKafkaConsumerFactory<String, byte[]>(consumerProperties).createConsumer();
	}

	private ReservationEvent event(String eventId, String actor) {
		return new ReservationEvent(eventId, Instant.parse("2026-10-26T12:00:00Z"),
				actor, "RESERVATION_CREATED", "RESERVATION", 7L, Map.of("newStatus", "PENDING"));
	}
}

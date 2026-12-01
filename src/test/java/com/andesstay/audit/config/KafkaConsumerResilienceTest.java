package com.andesstay.audit.config;

import com.andesstay.audit.application.AuditEventIngestionService;
import com.andesstay.audit.domain.AuditEvent;
import com.andesstay.audit.event.ReservationEvent;
import com.andesstay.audit.repository.AuditEventRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.kafka.test.utils.KafkaTestUtils.getCurrentOffset;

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
	private static final String GROUP_ID = "audit-service-group";

	@Autowired
	private EmbeddedKafkaBroker embeddedKafka;

	@Autowired
	private KafkaTemplate<Object, Object> dltKafkaTemplate;

	@Autowired
	private AuditEventRepository auditEventRepository;

	@Autowired
	private DefaultErrorHandler kafkaDefaultErrorHandler;

	@MockitoSpyBean
	private AuditEventIngestionService auditEventIngestionService;

	private final Map<Long, Integer> retryAttemptsByOffset = new ConcurrentHashMap<>();

	@BeforeEach
	void trackRetryAttempts() {
		retryAttemptsByOffset.clear();
		kafkaDefaultErrorHandler.setRetryListeners(
				(RetryListener) (record, exception, deliveryAttempt) ->
						retryAttemptsByOffset.put(record.offset(), deliveryAttempt));
	}

	@Test
	void consumeMensajeValidoYPersisteUnRegistroConEventId() throws Exception {
		ReservationEvent event = event("evt-valid-" + UUID.randomUUID(), "valid@andesstay.local");
		try (Consumer<String, byte[]> dltConsumer = createDltConsumer()) {
			seekDltConsumerToEnd(dltConsumer);
			long offset = sendToPartition(event);

			awaitConsumed(offset);
			assertThat(eventsWithId(event.eventId())).singleElement()
					.satisfies(saved -> assertThat(saved.getEventId()).isEqualTo(event.eventId()));
			assertNoDltRecords(dltConsumer);
		}
	}

	@Test
	void descartaMensajeDuplicadoYPersisteUnaSolaFilaSinEnviarAlDlt() throws Exception {
		String eventId = "evt-duplicate-" + UUID.randomUUID();
		ReservationEvent event = event(eventId, "duplicate@andesstay.local");
		try (Consumer<String, byte[]> dltConsumer = createDltConsumer()) {
			seekDltConsumerToEnd(dltConsumer);
			sendToPartition(event);
			long lastOffset = sendToPartition(event);

			awaitConsumed(lastOffset);
			assertThat(eventsWithId(eventId)).hasSize(1);
			assertNoDltRecords(dltConsumer);
		}
	}

	@Test
	void enviaJsonCorruptoAlDltSinBloquearElSiguienteMensajeDeLaParticion() throws Exception {
		byte[] corruptPayload = "{not-json".getBytes(StandardCharsets.UTF_8);
		ReservationEvent followingEvent = event("evt-after-corrupt-" + UUID.randomUUID(),
				"after-corrupt@andesstay.local");
		try (Consumer<String, byte[]> dltConsumer = createDltConsumer()) {
			seekDltConsumerToEnd(dltConsumer);
			long corruptOffset = sendToPartition(corruptPayload);
			long lastOffset = sendToPartition(followingEvent);

			awaitConsumed(lastOffset);
			assertThat(retryAttemptsByOffset).containsEntry(corruptOffset, 1);
			var deadLetters = KafkaTestUtils.getRecords(dltConsumer, Duration.ofSeconds(5), 1);
			assertThat(deadLetters.count()).isEqualTo(1);
			ConsumerRecord<String, byte[]> deadLetter = deadLetters.records(DLT_TOPIC).iterator().next();
			assertThat(deadLetter.value()).isEqualTo(corruptPayload);
			assertThat(eventsWithId(followingEvent.eventId())).hasSize(1);
		}
	}

	@Test
	void reintentaFalloTransitorioYPersisteSinEnviarAlDlt() throws Exception {
		String eventId = "evt-transient-" + UUID.randomUUID();
		ReservationEvent event = event(eventId, "transient@andesstay.local");
		AtomicInteger attempts = new AtomicInteger();
		doAnswer(invocation -> {
			if (attempts.incrementAndGet() == 1) {
				throw new IllegalStateException("simulated transient processing failure");
			}
			return invocation.callRealMethod();
		}).when(auditEventIngestionService).ingest(argThat(candidate -> candidate.eventId().equals(eventId)));

		try (Consumer<String, byte[]> dltConsumer = createDltConsumer()) {
			seekDltConsumerToEnd(dltConsumer);
			long offset = sendToPartition(event);

			awaitConsumed(offset);
			assertThat(attempts.get()).isEqualTo(2);
			assertThat(retryAttemptsByOffset).containsEntry(offset, 1);
			verify(auditEventIngestionService, times(2))
					.ingest(argThat(candidate -> candidate.eventId().equals(eventId)));
			assertThat(eventsWithId(eventId)).hasSize(1);
			assertNoDltRecords(dltConsumer);
		}
	}

	private long sendToPartition(Object value) throws Exception {
		return dltKafkaTemplate.send(EVENTS_TOPIC, 0, "reservation-7", value)
				.get(10, TimeUnit.SECONDS)
				.getRecordMetadata()
				.offset();
	}

	private void awaitConsumed(long offset) {
		Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
			var committedOffset = getCurrentOffset(
					embeddedKafka.getBrokersAsString(), GROUP_ID, EVENTS_TOPIC, 0);
			assertThat(committedOffset).isNotNull();
			assertThat(committedOffset.offset()).isGreaterThan(offset);
		});
	}

	private void seekDltConsumerToEnd(Consumer<String, byte[]> consumer) {
		embeddedKafka.consumeFromAnEmbeddedTopic(consumer, true, DLT_TOPIC);
	}

	private void assertNoDltRecords(Consumer<String, byte[]> consumer) {
		assertThat(KafkaTestUtils.getRecords(consumer, Duration.ofMillis(500)).count()).isZero();
	}

	private Consumer<String, byte[]> createDltConsumer() {
		Map<String, Object> consumerProperties = KafkaTestUtils.consumerProps(
				"resilience-dlt-check-" + UUID.randomUUID(), "false", embeddedKafka);
		consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		consumerProperties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		consumerProperties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
		return new DefaultKafkaConsumerFactory<String, byte[]>(consumerProperties).createConsumer();
	}

	private List<AuditEvent> eventsWithId(String eventId) {
		return auditEventRepository.findAll().stream()
				.filter(saved -> eventId.equals(saved.getEventId()))
				.toList();
	}

	private ReservationEvent event(String eventId, String actor) {
		return new ReservationEvent(eventId, Instant.parse("2026-10-26T12:00:00Z"),
				actor, "RESERVATION_CREATED", "RESERVATION", 7L, Map.of("newStatus", "PENDING"));
	}
}

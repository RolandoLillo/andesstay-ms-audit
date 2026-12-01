package com.andesstay.audit.application;

import com.andesstay.audit.domain.AuditEvent;
import com.andesstay.audit.event.ReservationEvent;
import com.andesstay.audit.port.AuditEventStore;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditEventIngestionServiceTest {

	@Test
	void mapeaEventoDeReservaCreadaAlModeloDeAuditoria() {
		AuditEventStore store = mock(AuditEventStore.class);
		AuditEventIngestionService service = new AuditEventIngestionService(store);
		ReservationEvent event = new ReservationEvent(
				"evt-1", Instant.parse("2026-10-26T12:00:00Z"), "cliente@x.cl",
				"RESERVATION_CREATED", "RESERVATION", 7L,
				Map.of("newStatus", "PENDING", "unitName", "Cabana 1", "guests", 2));

		service.ingest(event);

		ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
		verify(store).save(captor.capture());
		AuditEvent saved = captor.getValue();
		assertThat(saved.getOccurredAt()).isEqualTo(event.occurredAt());
		assertThat(saved.getEventId()).isEqualTo(event.eventId());
		assertThat(saved.getActor()).isEqualTo(event.actor());
		assertThat(saved.getAction()).isEqualTo(event.action());
		assertThat(saved.getResourceType()).isEqualTo(event.resourceType());
		assertThat(saved.getResourceId()).isEqualTo("7");
		assertThat(saved.getDetail()).contains("PENDING").contains("Cabana 1").contains("guests=2");
		assertThat(saved.getSeverity()).isEqualTo("INFO");
		assertThat(saved.getStatus()).isEqualTo("RESOLVED");
	}

	@Test
	void construyeDetalleDeCambioDeEstadoYToleraDetailNulo() {
		AuditEventStore store = mock(AuditEventStore.class);
		AuditEventIngestionService service = new AuditEventIngestionService(store);
		ReservationEvent statusChanged = new ReservationEvent(
				"evt-2", Instant.parse("2026-10-26T13:00:00Z"), "operador@x.cl",
				"RESERVATION_STATUS_CHANGED", "RESERVATION", 7L,
				Map.of("previousStatus", "PENDING", "newStatus", "CONFIRMED"));
		ReservationEvent withoutDetail = new ReservationEvent(
				"evt-3", Instant.parse("2026-10-26T14:00:00Z"), "sistema@x.cl",
				"RESERVATION_CREATED", "RESERVATION", 8L, null);

		service.ingest(statusChanged);
		service.ingest(withoutDetail);

		ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
		verify(store, org.mockito.Mockito.times(2)).save(captor.capture());
		assertThat(captor.getAllValues().get(0).getDetail()).isEqualTo("PENDING -> CONFIRMED");
		assertThat(captor.getAllValues().get(1).getDetail()).isEqualTo("action=RESERVATION_CREATED");
	}

	@Test
	void descartaEventoSiElEventIdYaExiste() {
		AuditEventStore store = mock(AuditEventStore.class);
		when(store.existsByEventId("evt-duplicate")).thenReturn(true);
		AuditEventIngestionService service = new AuditEventIngestionService(store);

		service.ingest(event("evt-duplicate"));

		verify(store).existsByEventId("evt-duplicate");
		verify(store, never()).save(any(AuditEvent.class));
	}

	@Test
	void descartaConflictoDeUnicidadPorCarreraSiElEventIdYaFueGuardado() {
		AuditEventStore store = mock(AuditEventStore.class);
		when(store.existsByEventId("evt-race")).thenReturn(false, true);
		doThrow(new DataIntegrityViolationException("duplicate event id"))
				.when(store).save(any(AuditEvent.class));
		AuditEventIngestionService service = new AuditEventIngestionService(store);

		assertThatCode(() -> service.ingest(event("evt-race"))).doesNotThrowAnyException();

		verify(store, times(2)).existsByEventId("evt-race");
		verify(store).save(any(AuditEvent.class));
	}

	@Test
	void normalizaEventIdEnBlancoANullYNoIntentaDeduplicarlo() {
		AuditEventStore store = mock(AuditEventStore.class);
		AuditEventIngestionService service = new AuditEventIngestionService(store);

		service.ingest(event("  "));

		ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
		verify(store).save(captor.capture());
		assertThat(captor.getValue().getEventId()).isNull();
		verify(store, never()).existsByEventId(any());
	}

	private ReservationEvent event(String eventId) {
		return new ReservationEvent(eventId, Instant.parse("2026-10-26T12:00:00Z"),
				"cliente@x.cl", "RESERVATION_CREATED", "RESERVATION", 7L, null);
	}
}

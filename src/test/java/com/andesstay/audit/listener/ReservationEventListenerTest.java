package com.andesstay.audit.listener;

import com.andesstay.audit.application.AuditEventIngestionService;
import com.andesstay.audit.event.ReservationEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;

class ReservationEventListenerTest {

	@Test
	void delegaElEventoAlServicioDeIngestion() {
		AuditEventIngestionService service = mock(AuditEventIngestionService.class);
		ReservationEventListener listener = new ReservationEventListener(service);
		ReservationEvent event = new ReservationEvent(
				"evt-1", Instant.parse("2026-10-26T12:00:00Z"), "cliente@x.cl",
				"RESERVATION_CREATED", "RESERVATION", 7L, null);
		listener.handleReservationEvent(event);

		verify(service).ingest(event);
	}
}

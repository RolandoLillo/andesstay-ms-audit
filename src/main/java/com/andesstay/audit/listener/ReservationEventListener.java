package com.andesstay.audit.listener;

import com.andesstay.audit.application.AuditEventIngestionService;
import com.andesstay.audit.event.ReservationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReservationEventListener {

	private final AuditEventIngestionService auditEventIngestionService;

	@KafkaListener(topics = "${audit.kafka.topic:reservations.events}", groupId = "audit-service-group")
	public void handleReservationEvent(ReservationEvent event) {
		auditEventIngestionService.ingest(event);
	}
}

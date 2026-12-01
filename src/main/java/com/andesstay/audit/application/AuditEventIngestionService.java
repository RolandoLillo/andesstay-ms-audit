package com.andesstay.audit.application;

import com.andesstay.audit.domain.AuditEvent;
import com.andesstay.audit.event.ReservationEvent;
import com.andesstay.audit.port.AuditEventStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditEventIngestionService {

	private final AuditEventStore auditEventStore;

	@Transactional
	public void ingest(ReservationEvent event) {
		log.info("Recibido evento de reserva: eventId={}, action={}, resourceId={}, actor={}",
				event.eventId(), event.action(), event.resourceId(), event.actor());
		String eventId = event.eventId();
		boolean hasEventId = eventId != null && !eventId.isBlank();
		if (hasEventId && auditEventStore.existsByEventId(eventId)) {
			log.info("Evento de auditoría duplicado descartado: eventId={}", eventId);
			return;
		}
		AuditEvent auditEvent = AuditEvent.builder()
				.eventId(hasEventId ? eventId : null)
				.occurredAt(event.occurredAt())
				.actor(event.actor())
				.action(event.action())
				.resourceType(event.resourceType())
				.resourceId(String.valueOf(event.resourceId()))
				.detail(buildDetail(event))
				.severity("INFO")
				.status("RESOLVED")
				.build();
		try {
			auditEventStore.save(auditEvent);
		} catch (DataIntegrityViolationException ex) {
			if (hasEventId && auditEventStore.existsByEventId(eventId)) {
				log.info("Evento de auditoría duplicado descartado tras conflicto concurrente: eventId={}", eventId);
				return;
			}
			throw ex;
		}
		log.info("Registro de auditoría persistido para resourceId={} con action={}",
				event.resourceId(), event.action());
	}

	private String buildDetail(ReservationEvent event) {
		StringBuilder detail = new StringBuilder();
		Map<String, Object> eventDetail = event.detail();
		String previousStatus = null;
		String newStatus = null;
		String unitName = null;
		Object guests = null;
		if (eventDetail != null) {
			Object prev = eventDetail.get("previousStatus");
			if (prev != null) {
				previousStatus = String.valueOf(prev);
			}
			Object neu = eventDetail.get("newStatus");
			if (neu != null) {
				newStatus = String.valueOf(neu);
			}
			Object unit = eventDetail.get("unitName");
			if (unit != null) {
				unitName = String.valueOf(unit);
			}
			guests = eventDetail.get("guests");
		}
		if (previousStatus != null && !previousStatus.isBlank() && newStatus != null && !newStatus.isBlank()) {
			detail.append(previousStatus).append(" -> ").append(newStatus);
		} else if (newStatus != null && !newStatus.isBlank()) {
			detail.append("newStatus=").append(newStatus);
		} else {
			detail.append("action=").append(event.action());
		}
		if (unitName != null && !unitName.isBlank()) {
			if (detail.length() > 0) {
				detail.append("; ");
			}
			detail.append("unitName=").append(unitName);
		}
		if (guests != null) {
			if (detail.length() > 0) {
				detail.append("; ");
			}
			detail.append("guests=").append(guests);
		}
		return detail.toString();
	}
}

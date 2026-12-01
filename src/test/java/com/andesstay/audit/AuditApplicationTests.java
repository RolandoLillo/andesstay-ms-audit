package com.andesstay.audit;

import com.andesstay.audit.domain.AuditEvent;
import com.andesstay.audit.repository.AuditEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class AuditApplicationTests {

	@Autowired
	private AuditEventRepository auditEventRepository;

	@Test
	void contextLoads() {
	}

	@Test
	@Transactional
	void permiteEventIdNuloYRechazaEventIdDuplicado() {
		auditEventRepository.saveAndFlush(auditEvent(null));
		auditEventRepository.saveAndFlush(auditEvent(null));

		auditEventRepository.saveAndFlush(auditEvent("evt-unique-test"));
		assertThat(auditEventRepository.existsByEventId("evt-unique-test")).isTrue();
		assertThatThrownBy(() -> auditEventRepository.saveAndFlush(auditEvent("evt-unique-test")))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private AuditEvent auditEvent(String eventId) {
		return AuditEvent.builder()
				.eventId(eventId)
				.occurredAt(Instant.parse("2026-10-26T12:00:00Z"))
				.actor("test")
				.action("RESERVATION_CREATED")
				.resourceType("RESERVATION")
				.resourceId("7")
				.detail("test")
				.severity("INFO")
				.status("RESOLVED")
				.build();
	}
}

package com.andesstay.audit.infrastructure.persistence;

import com.andesstay.audit.domain.AuditEvent;
import com.andesstay.audit.port.AuditEventStore;
import com.andesstay.audit.repository.AuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaAuditEventStore implements AuditEventStore {

	private final AuditEventRepository auditEventRepository;

	@Override
	public void save(AuditEvent auditEvent) {
		auditEventRepository.save(auditEvent);
	}
}

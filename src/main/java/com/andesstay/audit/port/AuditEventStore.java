package com.andesstay.audit.port;

import com.andesstay.audit.domain.AuditEvent;

public interface AuditEventStore {

	boolean existsByEventId(String eventId);

	void save(AuditEvent auditEvent);
}

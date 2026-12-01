package com.andesstay.audit.port;

import com.andesstay.audit.domain.AuditEvent;

public interface AuditEventStore {

	void save(AuditEvent auditEvent);
}

-- Datos de ejemplo de auditoria. Idempotente: solo se insertan si audit_event esta vacia,
-- porque spring.sql.init.mode=always ejecuta este script en cada arranque del servicio.
INSERT INTO audit_event (occurred_at, actor, action, resource_type, resource_id, detail, severity, status)
SELECT CAST(v.occurred_at AS TIMESTAMP WITH TIME ZONE), v.actor, v.action, v.resource_type, v.resource_id, v.detail, v.severity, v.status
FROM (VALUES
('2026-10-12T09:00:00Z', 'operador@andesstay.local', 'RESERVATION_CREATED', 'RESERVATION', '1', 'Nueva reserva creada para Cabaña A', 'INFO', 'RESOLVED'),
('2026-10-12T10:30:00Z', 'operador@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '1', 'CREADA -> CONFIRMADA', 'INFO', 'RESOLVED'),
('2026-10-13T11:00:00Z', 'cliente@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '1', 'CONFIRMADA -> CHECKIN_PENDIENTE', 'INFO', 'RESOLVED'),
('2026-10-14T14:00:00Z', 'operador@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '1', 'CHECKIN_PENDIENTE -> EN_ESTADIA', 'INFO', 'RESOLVED'),
('2026-10-15T18:00:00Z', 'operador@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '1', 'EN_ESTADIA -> CHECKOUT', 'INFO', 'RESOLVED'),
('2026-10-12T09:15:00Z', 'operador@andesstay.local', 'RESERVATION_CREATED', 'RESERVATION', '2', 'Nueva reserva creada para Cabaña B', 'INFO', 'RESOLVED'),
('2026-10-13T08:00:00Z', 'cliente@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '2', 'CREADA -> CONFIRMADA', 'INFO', 'RESOLVED'),
('2026-10-14T09:30:00Z', 'cliente@andesstay.local', 'CANCELATION_REQUEST', 'RESERVATION', '2', 'Cancelación solicitada por el cliente', 'WARN', 'OPEN'),
('2026-10-15T12:00:00Z', 'admin@andesstay.local', 'CATALOG_UPDATED', 'UNIT', '10', 'Precio actualizado de Cabaña A', 'INFO', 'RESOLVED'),
('2026-10-15T13:45:00Z', 'admin@andesstay.local', 'CATALOG_UPDATED', 'UNIT', '11', 'Precio actualizado de Cabaña B', 'INFO', 'RESOLVED'),
('2026-10-16T10:00:00Z', 'sistema@andesstay.local', 'PAYMENT_CONFIRMED', 'RESERVATION', '3', 'Pago confirmado vía Stripe', 'INFO', 'RESOLVED'),
('2026-10-16T15:00:00Z', 'sistema@andesstay.local', 'PAYMENT_FAILED', 'RESERVATION', '4', 'Fallo en el cobro de la tarjeta', 'ERROR', 'NEED_REVIEW'),
('2026-10-17T09:00:00Z', 'operador@andesstay.local', 'INCIDENT_REPORTED', 'INCIDENT', '1', 'Pedido de desayuno no entregado', 'WARN', 'OPEN'),
('2026-10-17T11:30:00Z', 'cliente@andesstay.local', 'INCIDENT_REPORTED', 'INCIDENT', '2', 'Servicio de lavandería solicitado', 'WARN', 'NEED_REVIEW'),
('2026-10-18T08:00:00Z', 'admin@andesstay.local', 'USER_ROLE_CHANGED', 'USER', 'u-1', 'Rol actualizado: Cliente -> Operador', 'INFO', 'RESOLVED'),
('2026-10-18T09:00:00Z', 'sistema@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '3', 'CONFIRMADA -> CHECKIN_PENDIENTE', 'INFO', 'OPEN'),
('2026-10-18T10:00:00Z', 'operador@andesstay.local', 'RESERVATION_STATUS_CHANGED', 'RESERVATION', '4', 'CREADA -> CANCELADA', 'WARN', 'RESOLVED'),
('2026-10-18T11:00:00Z', 'sistema@andesstay.local', 'PAYMENT_CONFIRMED', 'RESERVATION', '5', 'Pago confirmado vía transferencia', 'INFO', 'RESOLVED'),
('2026-10-18T12:00:00Z', 'cliente@andesstay.local', 'INCIDENT_REPORTED', 'INCIDENT', '3', 'Wifi inestable en Cabaña C', 'WARN', 'OPEN'),
('2026-10-18T13:00:00Z', 'admin@andesstay.local', 'AUDIT_EXPORT', 'AUDIT', '1', 'Exportación de reporte mensual', 'INFO', 'RESOLVED')
) AS v(occurred_at, actor, action, resource_type, resource_id, detail, severity, status)
WHERE NOT EXISTS (SELECT 1 FROM audit_event);

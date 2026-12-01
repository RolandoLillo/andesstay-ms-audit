package com.andesstay.audit.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"spring.kafka.bootstrap-servers=127.0.0.1:1",
		"spring.kafka.admin.auto-create=true",
		"spring.kafka.admin.fail-fast=false",
		"spring.kafka.admin.operation-timeout=1s",
		"spring.kafka.admin.properties.request.timeout.ms=1000",
		"spring.kafka.admin.properties.default.api.timeout.ms=2000",
		"spring.kafka.listener.auto-startup=false"
})
class KafkaAdminUnavailableBrokerTest {

	@Test
	void startsContextWithoutFatalKafkaAdminWhenBrokerIsUnavailable() {
	}
}

package com.andesstay.audit.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.kafka.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class KafkaConsumerConfig {

	@Bean
	public KafkaTemplate<Object, Object> dltKafkaTemplate(KafkaProperties kafkaProperties) {
		DefaultKafkaProducerFactory<Object, Object> producerFactory = new DefaultKafkaProducerFactory<>(
				kafkaProperties.buildProducerProperties(), dltSerializer(), dltSerializer());
		return new KafkaTemplate<>(producerFactory);
	}

	@Bean
	public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
			KafkaTemplate<Object, Object> dltKafkaTemplate,
			@Value("${audit.kafka.dlt-topic:reservations.events.DLT}") String dltTopic) {
		return new DeadLetterPublishingRecoverer(dltKafkaTemplate,
				(record, exception) -> new TopicPartition(dltTopic, -1));
	}

	@Bean
	public DefaultErrorHandler kafkaDefaultErrorHandler(
			DeadLetterPublishingRecoverer recoverer,
			@Value("${audit.kafka.retry.interval-ms:1000}") long retryIntervalMs,
			@Value("${audit.kafka.retry.max-retries:3}") long maxRetries) {
		DefaultErrorHandler errorHandler = new DefaultErrorHandler(
				recoverer, new FixedBackOff(retryIntervalMs, maxRetries));
		errorHandler.addNotRetryableExceptions(DeserializationException.class);
		return errorHandler;
	}

	@Bean
	public ConcurrentKafkaListenerContainerFactory<Object, Object> kafkaListenerContainerFactory(
			ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
			ConsumerFactory<Object, Object> consumerFactory,
			DefaultErrorHandler kafkaDefaultErrorHandler) {
		ConcurrentKafkaListenerContainerFactory<Object, Object> factory =
				new ConcurrentKafkaListenerContainerFactory<>();
		configurer.configure(factory, consumerFactory);
		factory.setCommonErrorHandler(kafkaDefaultErrorHandler);
		return factory;
	}

	@Bean
	public NewTopic reservationsEventsDlt(
			@Value("${audit.kafka.dlt-topic:reservations.events.DLT}") String dltTopic,
			@Value("${audit.kafka.dlt-partitions:3}") int partitions,
			@Value("${audit.kafka.dlt-replicas:3}") int replicas) {
		return TopicBuilder.name(dltTopic)
				.partitions(partitions)
				.replicas(replicas)
				.build();
	}

	private Serializer<Object> dltSerializer() {
		Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
		delegates.put(byte[].class, new ByteArraySerializer());
		delegates.put(String.class, new StringSerializer());
		delegates.put(Object.class, new JsonSerializer<>());
		return new DelegatingByTypeSerializer(delegates, true);
	}
}

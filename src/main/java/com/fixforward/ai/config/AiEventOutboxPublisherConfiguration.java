package com.fixforward.ai.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Declares the AI Service producer exchange only when the outbox publisher
 * is explicitly enabled.
 *
 * Consumer queues and dead-letter topology are owned by consumer services.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "fixforward.ai.outbox.publisher",
        name = "enabled",
        havingValue = "true")
public class AiEventOutboxPublisherConfiguration {

    @Bean
    public TopicExchange fixForwardEventsExchange(
            @Value("${fixforward.ai.outbox.exchange:fixforward.events}")
            String exchangeName) {

        return new TopicExchange(exchangeName, true, false);
    }
}
package com.fixforward.ai.config;

import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.context.annotation.Configuration;

/**
 * Enables Spring Rabbit listener infrastructure.
 *
 * Concrete listener endpoints are intentionally not declared here.
 * Queue bindings and message contracts must follow the jointly
 * approved FixForward RabbitMQ architecture.
 */
@Configuration(proxyBeanMethods = false)
@EnableRabbit
public class RabbitMqConsumerConfiguration {
}
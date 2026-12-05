package com.fixforward.ai;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.rabbitmq.host=127.0.0.1",
        "spring.rabbitmq.port=5672",
        "spring.rabbitmq.username=rabbit-test-user",
        "spring.rabbitmq.password=rabbit-test-password",
        "spring.rabbitmq.virtual-host=/"
})
class RabbitMqConsumerConfigurationTests {

    @Autowired
    private ConnectionFactory connectionFactory;

    @Autowired
    private RabbitListenerEndpointRegistry listenerRegistry;

    @Test
    void createsRabbitMqConnectionFactoryFromExternalConfiguration() {
        CachingConnectionFactory factory =
                assertInstanceOf(
                        CachingConnectionFactory.class,
                        connectionFactory);

        assertEquals("127.0.0.1", factory.getHost());
        assertEquals(5672, factory.getPort());
        assertEquals("rabbit-test-user", factory.getUsername());
        assertEquals("/", factory.getVirtualHost());
    }

    @Test
    void enablesListenerInfrastructureWithoutInventingQueueBindings() {
        assertNotNull(listenerRegistry);

        assertTrue(
                listenerRegistry.getListenerContainerIds().isEmpty(),
                "No concrete listener should be registered before the joint event contract is approved.");
    }
}
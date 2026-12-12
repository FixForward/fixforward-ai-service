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
@SpringBootTest(properties = {
    "spring.flyway.enabled=false", "spring.rabbitmq.host=127.0.0.1",
    "spring.rabbitmq.port=5672", "spring.rabbitmq.username=rabbit-test-user",
    "spring.rabbitmq.password=rabbit-test-password", "spring.rabbitmq.virtual-host=/",
    // Disable the custom listener factory startup; the test only verifies endpoint registration.
    "fixforward.ai.consumer.listener-auto-startup=false"
})
class RabbitMqConsumerConfigurationTests {
    @Autowired ConnectionFactory connectionFactory;
    @Autowired RabbitListenerEndpointRegistry listenerRegistry;
    @Test void createsConnectionFactoryFromExternalConfiguration() {
        CachingConnectionFactory factory = assertInstanceOf(CachingConnectionFactory.class, connectionFactory);
        assertEquals("127.0.0.1", factory.getHost());
        assertEquals(5672, factory.getPort());
        assertEquals("rabbit-test-user", factory.getUsername());
        assertEquals("/", factory.getVirtualHost());
    }
    @Test void registersConcreteRepairRequestSubmittedListener() {
        assertNotNull(listenerRegistry);
        assertEquals(2, listenerRegistry.getListenerContainers().size(),
                "Both RepairRequestSubmitted and RepairJobStatusChanged listener endpoints must be registered.");
    }
}
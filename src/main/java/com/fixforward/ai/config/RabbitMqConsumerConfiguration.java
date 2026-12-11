package com.fixforward.ai.config;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
/** AI Service-owned consumer topology for RepairRequestSubmitted v1. */
@Configuration(proxyBeanMethods = false)
@EnableRabbit
public class RabbitMqConsumerConfiguration {
    public static final String EVENTS_EXCHANGE = "fixforward.events";
    public static final String SUBMITTED_ROUTING_KEY = "repair-request.submitted.v1";
    public static final String DEAD_LETTER_EXCHANGE = "fixforward.events.dlx";
    public static final String SUBMITTED_DEAD_LETTER_ROUTING_KEY = "ai-service.repair-request-submitted.dead";
    @Bean public TopicExchange fixforwardEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }
    @Bean public DirectExchange fixforwardEventsDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }
    @Bean public Queue repairRequestSubmittedQueue(
            @Value("${fixforward.ai.consumer.repair-request-submitted.queue}") String queueName) {
        return QueueBuilder.durable(queueName).deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(SUBMITTED_DEAD_LETTER_ROUTING_KEY).build();
    }
    @Bean public Binding repairRequestSubmittedBinding(
            @Qualifier("repairRequestSubmittedQueue") Queue queue,
            @Qualifier("fixforwardEventsExchange") TopicExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(SUBMITTED_ROUTING_KEY);
    }
    @Bean public Queue repairRequestSubmittedDeadLetterQueue(
            @Value("${fixforward.ai.consumer.repair-request-submitted.dlq}") String queueName) {
        return QueueBuilder.durable(queueName).build();
    }
    @Bean public Binding repairRequestSubmittedDeadLetterBinding(
            @Qualifier("repairRequestSubmittedDeadLetterQueue") Queue queue,
            @Qualifier("fixforwardEventsDeadLetterExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(SUBMITTED_DEAD_LETTER_ROUTING_KEY);
    }
    @Bean public MessageConverter rabbitMessageConverter() { return new JacksonJsonMessageConverter(); }
    @Bean public MethodInterceptor rabbitListenerRetryAdvice(
            @Value("${fixforward.ai.consumer.retry.max-retries:2}") int maxRetries,
            @Value("${fixforward.ai.consumer.retry.initial-interval:30000}") long initialInterval,
            @Value("${fixforward.ai.consumer.retry.multiplier:2.0}") double multiplier,
            @Value("${fixforward.ai.consumer.retry.max-interval:300000}") long maxInterval) {
        return RetryInterceptorBuilder.stateless().maxRetries(maxRetries)
                .backOffOptions(initialInterval, multiplier, maxInterval)
                .recoverer(new RejectAndDontRequeueRecoverer()).build();
    }
    @Bean public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory, MessageConverter rabbitMessageConverter,
            MethodInterceptor rabbitListenerRetryAdvice,
            @Value("${fixforward.ai.consumer.listener-auto-startup:true}") boolean autoStartup) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(rabbitMessageConverter);
        factory.setAdviceChain(rabbitListenerRetryAdvice);
        factory.setDefaultRequeueRejected(false);
        factory.setAutoStartup(autoStartup);
        return factory;
    }
    public static final String REPAIR_JOB_STATUS_ROUTING_KEY = "repair-job.status-changed.v1";
    public static final String REPAIR_JOB_STATUS_DLQ_ROUTING_KEY = "ai-service.repair-job-status-changed.dead";

    @Bean
    public Queue repairJobStatusChangedQueue(
            @Value("${fixforward.ai.consumer.repair-job-status-changed.queue}") String queueName) {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(REPAIR_JOB_STATUS_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding repairJobStatusChangedBinding(
            @Qualifier("repairJobStatusChangedQueue") Queue queue,
            @Qualifier("fixforwardEventsExchange") TopicExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(REPAIR_JOB_STATUS_ROUTING_KEY);
    }

    @Bean
    public Queue repairJobStatusChangedDeadLetterQueue(
            @Value("${fixforward.ai.consumer.repair-job-status-changed.dlq}") String queueName) {
        return QueueBuilder.durable(queueName).build();
    }

    @Bean
    public Binding repairJobStatusChangedDeadLetterBinding(
            @Qualifier("repairJobStatusChangedDeadLetterQueue") Queue queue,
            @Qualifier("fixforwardEventsDeadLetterExchange") DirectExchange exchange) {
        return BindingBuilder.bind(queue).to(exchange).with(REPAIR_JOB_STATUS_DLQ_ROUTING_KEY);
    }
}
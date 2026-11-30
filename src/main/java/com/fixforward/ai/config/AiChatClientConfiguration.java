package com.fixforward.ai.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the shared Spring AI ChatClient used by AI orchestration components.
 * Provider selection and credentials are supplied by Spring AI configuration.
 */
@Configuration(proxyBeanMethods = false)
public class AiChatClientConfiguration {

    @Bean
    ChatClient fixForwardChatClient(ChatClient.Builder builder) {
        return builder.build();
    }
}

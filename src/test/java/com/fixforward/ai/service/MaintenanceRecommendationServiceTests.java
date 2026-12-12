package com.fixforward.ai.service;
import com.fixforward.ai.client.ProductServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class MaintenanceRecommendationServiceTests {
    @Test void refusesGroundedRecommendationWhenHistoryToolWasNotCalled(){
        ChatClient chat=mock(ChatClient.class);ChatClient.ChatClientRequestSpec request=mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec response=mock(ChatClient.CallResponseSpec.class);
        ProductServiceClient product=mock(ProductServiceClient.class);PromptVersionService prompts=mock(PromptVersionService.class);
        when(prompts.getActive("MAINTENANCE_RECOMMENDATION_ASSISTANT")).thenReturn(
            new PromptVersionService.VersionedPrompt("MAINTENANCE_RECOMMENDATION_ASSISTANT","v1","system"));
        when(chat.prompt()).thenReturn(request);when(request.system(anyString())).thenReturn(request);
        when(request.tools(any())).thenReturn(request);when(request.user(anyString())).thenReturn(request);
        when(request.call()).thenReturn(response);when(response.content()).thenReturn("Change filter every 3 months.");
        var result=new MaintenanceRecommendationService(chat,product,prompts).recommend(
            java.util.UUID.randomUUID(),java.util.UUID.randomUUID().toString(),"token","When should I clean it?");
        assertFalse(result.grounded());verifyNoInteractions(product);
    }
}

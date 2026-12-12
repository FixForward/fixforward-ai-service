package com.fixforward.ai.tool;
import com.fixforward.ai.client.ProductServiceClient;
import com.fixforward.ai.dto.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MaintenanceHistoryToolTests {
    @Test void onlyReturnsMaintenanceRepairAndInspectionRecordsForBoundProduct() {
        UUID productId=UUID.randomUUID();String token="customer-jwt";
        ProductServiceClient client=mock(ProductServiceClient.class);
        var product=new ProductPassportProductDto(productId,"Washer","",null,null,null,
            null,null,null,null,null,null);
        var passport=new ProductPassportDto(product,List.of(
            new ProductHistoryReferenceDto(UUID.randomUUID(),productId,"MAINTENANCE",UUID.randomUUID(),"product","Filter cleaned",LocalDateTime.now()),
            new ProductHistoryReferenceDto(UUID.randomUUID(),productId,"REPAIR_COMPLETED",UUID.randomUUID(),"booking","Pump replaced",LocalDateTime.now()),
            new ProductHistoryReferenceDto(UUID.randomUUID(),productId,"PRODUCT_CREATED",UUID.randomUUID(),"product","Registered",LocalDateTime.now())));
        when(client.getProductPassport(productId,token)).thenReturn(passport);
        var tool=new MaintenanceHistoryTool(client,productId,token);
        var result=tool.getAuthorizedMaintenanceHistory();
        assertTrue(tool.wasInvoked());assertEquals(2,result.records().size());
        verify(client).getProductPassport(productId,token);
    }
}

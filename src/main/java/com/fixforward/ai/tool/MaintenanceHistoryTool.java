package com.fixforward.ai.tool;
import com.fixforward.ai.client.ProductServiceClient;
import com.fixforward.ai.dto.*;
import org.springframework.ai.tool.annotation.Tool;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
/** Request-bound, read-only tool. Product ID and customer JWT are never model arguments. */
public class MaintenanceHistoryTool {
    private final ProductServiceClient productClient;
    private final UUID productId;
    private final String customerToken;
    private final AtomicBoolean invoked=new AtomicBoolean();
    private MaintenanceHistoryContext context;
    public MaintenanceHistoryTool(ProductServiceClient client,UUID productId,String token){
        this.productClient=client;this.productId=productId;this.customerToken=token;
    }
    @Tool(name="get_authorized_maintenance_history",
      description="Retrieve maintenance, repair and inspection history for the one product already authorized for this customer. Accepts no product ID or user ID.")
    public MaintenanceHistoryContext getAuthorizedMaintenanceHistory(){
        ProductPassportDto passport=productClient.getProductPassport(productId,customerToken);
        List<MaintenanceRecordSummary> records=passport.historyReferences()==null?List.of():
          passport.historyReferences().stream().filter(this::isMaintenanceRelated)
            .map(h->new MaintenanceRecordSummary(h.historyType(),h.description(),h.recordedAt())).toList();
        context=new MaintenanceHistoryContext(passport.product().name(),records);
        invoked.set(true);return context;
    }
    private boolean isMaintenanceRelated(ProductHistoryReferenceDto h){
        if(h.historyType()==null)return false;
        String type=h.historyType().toUpperCase(java.util.Locale.ROOT);
        return type.contains("MAINTENANCE")||type.contains("REPAIR")||type.contains("INSPECTION");
    }
    public boolean wasInvoked(){return invoked.get();}
    public MaintenanceHistoryContext context(){return context;}
}

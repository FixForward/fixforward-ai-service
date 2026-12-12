package com.fixforward.ai.event;
import com.fixforward.ai.service.RepairProgressEventStore;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
@Component
public class RepairJobStatusChangedListener {
    private final RepairProgressEventStore eventStore;
    public RepairJobStatusChangedListener(RepairProgressEventStore eventStore) { this.eventStore = eventStore; }
    @RabbitListener(queues = "${fixforward.ai.consumer.repair-job-status-changed.queue}")
    public void onRepairJobStatusChanged(RepairJobStatusChangedEvent event) {
        if (event == null) throw new IllegalArgumentException("Repair job status event must not be null.");
        event.validate();
        eventStore.record(event);
    }
}

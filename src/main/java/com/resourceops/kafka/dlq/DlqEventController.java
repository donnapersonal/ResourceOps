package com.resourceops.kafka.dlq;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dlq-events")
public class DlqEventController {

    private final DlqEventService dlqEventService;

    public DlqEventController(DlqEventService dlqEventService) {
        this.dlqEventService = dlqEventService;
    }

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<List<DlqEventResponse>> openEvents() {
        return ResponseEntity.ok(dlqEventService.openEvents());
    }

    @PostMapping("/{id}/replay")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<DlqEventResponse> replay(@PathVariable Long id) {
        return ResponseEntity.ok(dlqEventService.replay(id));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<DlqEventResponse> resolve(@PathVariable Long id) {
        return ResponseEntity.ok(dlqEventService.resolve(id));
    }
}

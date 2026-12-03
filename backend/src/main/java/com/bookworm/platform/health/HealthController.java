package com.bookworm.platform.health;

import com.bookworm.contract.api.PlatformApi;
import com.bookworm.contract.model.HealthStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Implements the health operation of the contract; the path and verb come from {@link PlatformApi}. */
@RestController
public class HealthController implements PlatformApi {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @Override
    public ResponseEntity<HealthStatus> getHealth() {
        healthService.requireReady();
        return ResponseEntity.ok(new HealthStatus(HealthStatus.StatusEnum.UP));
    }
}

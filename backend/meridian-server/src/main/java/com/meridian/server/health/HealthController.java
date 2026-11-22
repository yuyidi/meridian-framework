package com.meridian.server.health;

import com.meridian.platform.core.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {
    @GetMapping("/health")
    public Result<HealthResponse> health() {
        return Result.success(new HealthResponse("meridian-framework", "UP"));
    }
}

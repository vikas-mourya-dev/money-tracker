package com.moneytracker.common.web;

import java.time.Instant;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A public smoke-test endpoint the Android app can call to check it reaches the API. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "System")
public class PingController {

    @GetMapping("/ping")
    @Operation(summary = "Check the API is reachable")
    Map<String, Object> ping() {
        return Map.of("status", "ok", "time", Instant.now().toString());
    }
}

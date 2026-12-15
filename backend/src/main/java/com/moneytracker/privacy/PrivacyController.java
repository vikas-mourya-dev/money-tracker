package com.moneytracker.privacy;

import java.time.LocalDate;
import java.util.Map;

import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Privacy")
@SecurityRequirement(name = "bearer")
@PreAuthorize("isAuthenticated()")
class PrivacyController {

    private final PrivacyService service;

    PrivacyController(PrivacyService service) {
        this.service = service;
    }

    @GetMapping("/export")
    @Operation(summary = "Download all of your data as one JSON file")
    ResponseEntity<Map<String, Object>> export() {
        String name = "money-tracker-export-" + LocalDate.now() + ".json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(service.export(CurrentUser.id()));
    }

    record DeleteAccountRequest(@Size(max = 72) String password, @Size(max = 10) String confirm) {
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete your account and all its data for good",
            description = "Send your password, or for an account without one (Google sign-in) confirm=DELETE.")
    void delete(@RequestBody(required = false) @Valid DeleteAccountRequest req) {
        DeleteAccountRequest r = req == null ? new DeleteAccountRequest(null, null) : req;
        service.delete(CurrentUser.id(), r.password(), r.confirm());
    }
}

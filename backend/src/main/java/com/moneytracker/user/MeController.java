package com.moneytracker.user;

import com.moneytracker.common.security.CurrentUser;
import com.moneytracker.user.UserDtos.MeResponse;
import com.moneytracker.user.UserDtos.PreferencesResponse;
import com.moneytracker.user.UserDtos.UpdateMeRequest;
import com.moneytracker.user.UserDtos.UpdatePreferencesRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Me")
@SecurityRequirement(name = "bearer")
class MeController {

    private final MeService me;

    MeController(MeService me) {
        this.me = me;
    }

    @GetMapping
    @Operation(summary = "The signed-in user's profile, roles and permissions")
    MeResponse get() {
        return me.get(CurrentUser.id());
    }

    @PatchMapping
    @Operation(summary = "Update name, base currency or timezone")
    MeResponse update(@Valid @RequestBody UpdateMeRequest req) {
        return me.update(CurrentUser.id(), req);
    }

    @PutMapping("/currency")
    @Operation(summary = "Switch the account's currency; relabels every amount, no conversion")
    MeResponse changeCurrency(@Valid @RequestBody UserDtos.ChangeCurrencyRequest req) {
        return me.changeCurrency(CurrentUser.id(), req.currency());
    }

    @GetMapping("/preferences")
    @Operation(summary = "Defaults and notification settings")
    PreferencesResponse preferences() {
        return me.preferences(CurrentUser.id());
    }

    @PutMapping("/preferences")
    @Operation(summary = "Update notification settings")
    PreferencesResponse updatePreferences(@Valid @RequestBody UpdatePreferencesRequest req) {
        return me.updatePreferences(CurrentUser.id(), req);
    }
}

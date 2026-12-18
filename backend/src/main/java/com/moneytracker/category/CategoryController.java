package com.moneytracker.category;

import java.util.List;
import java.util.UUID;

import com.moneytracker.category.CategoryDtos.CategoryView;
import com.moneytracker.category.CategoryDtos.CreateCategoryRequest;
import com.moneytracker.category.CategoryDtos.UpdateCategoryRequest;
import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories")
@SecurityRequirement(name = "bearer")
class CategoryController {

    private final CategoryService service;
    private final CategoryPrefService prefs;

    CategoryController(CategoryService service, CategoryPrefService prefs) {
        this.service = service;
        this.prefs = prefs;
    }

    @GetMapping("/prefs")
    @PreAuthorize("hasAuthority('category:read')")
    @Operation(summary = "Your pinned and hidden categories; categories not listed are unpinned and shown")
    List<CategoryPrefService.PrefView> prefs() {
        return prefs.list(CurrentUser.id());
    }

    @PutMapping("/{id}/prefs")
    @PreAuthorize("hasAuthority('category:read')")
    @Operation(summary = "Pin (with an order) or hide a category, built-in ones too")
    CategoryPrefService.PrefView setPrefs(@PathVariable UUID id, @Valid @RequestBody CategoryPrefService.PrefRequest req) {
        return prefs.set(CurrentUser.id(), id, req);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('category:read')")
    @Operation(summary = "Built-in and your own categories")
    List<CategoryView> list(@RequestParam(required = false) CategoryType type,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(CurrentUser.id(), type, includeArchived);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('category:write')")
    CategoryView create(@Valid @RequestBody CreateCategoryRequest req) {
        return service.create(CurrentUser.id(), req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('category:write')")
    CategoryView update(@PathVariable UUID id, @Valid @RequestBody UpdateCategoryRequest req) {
        return service.update(CurrentUser.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('category:write')")
    @Operation(summary = "Delete your own unused category; one in use is archived instead")
    ResponseEntity<?> delete(@PathVariable UUID id) {
        UUID userId = CurrentUser.id();
        return service.delete(userId, id) ? ResponseEntity.noContent().build()
                : ResponseEntity.ok(CategoryView.of(service.visible(userId, id)));
    }
}

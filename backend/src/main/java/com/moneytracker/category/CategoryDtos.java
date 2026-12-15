package com.moneytracker.category;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CategoryDtos {

    private CategoryDtos() {
    }

    public record CreateCategoryRequest(
            UUID id,
            @NotBlank @Size(max = 100) String name,
            @NotNull CategoryType type,
            UUID parentId,
            @Size(max = 50) String icon,
            @Pattern(regexp = "#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?") String color) {
    }

    public record UpdateCategoryRequest(
            @Size(min = 1, max = 100) String name,
            UUID parentId,
            @Size(max = 50) String icon,
            @Pattern(regexp = "#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?") String color,
            Boolean archived) {
    }

    public record CategoryView(UUID id, String name, CategoryType type, UUID parentId, String icon, String color,
            boolean system, boolean archived) {

        public static CategoryView of(Category c) {
            return new CategoryView(c.getId(), c.getName(), c.getType(), c.getParentId(), c.getIcon(), c.getColor(),
                    c.isSystem(), c.isArchived());
        }
    }
}

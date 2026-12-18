package com.moneytracker.category;

import java.time.Instant;
import java.util.UUID;

import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A category. System categories have no user and are shared by everyone. */
@Entity
@Table(name = "categories")
public class Category {

    @Id
    private UUID id;
    private UUID userId;
    private UUID parentId;
    private String name;

    @Enumerated(EnumType.STRING)
    private CategoryType type;

    private String icon;
    private String color;
    private boolean archived;

    @CreationTimestamp
    @javax.persistence.Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected Category() {
    }

    public Category(UUID id, UUID userId, String name, CategoryType type) {
        this.id = id == null ? UUID.randomUUID() : id;
        this.userId = userId;
        this.name = name;
        this.type = type;
    }

    public boolean isSystem() {
        return userId == null;
    }

    public boolean isVisibleTo(UUID user) {
        return userId == null || userId.equals(user);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getParentId() {
        return parentId;
    }

    public void setParentId(UUID parentId) {
        this.parentId = parentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public CategoryType getType() {
        return type;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

package com.moneytracker.category;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.moneytracker.category.CategoryDtos.CategoryView;
import com.moneytracker.category.CategoryDtos.CreateCategoryRequest;
import com.moneytracker.category.CategoryDtos.UpdateCategoryRequest;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository categories;
    private final JdbcTemplate jdbc;

    public CategoryService(CategoryRepository categories, JdbcTemplate jdbc) {
        this.categories = categories;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<CategoryView> list(UUID userId, CategoryType type, boolean includeArchived) {
        return categories.findVisible(userId, type, includeArchived).stream().map(CategoryView::of).toList();
    }

    @Transactional
    public CategoryView create(UUID userId, CreateCategoryRequest req) {
        if (req.id() != null) {
            var existing = categories.findById(req.id());
            if (existing.isPresent()) {
                if (userId.equals(existing.get().getUserId())) {
                    return CategoryView.of(existing.get());
                }
                throw ApiException.conflict("id-taken", "That id is already in use.");
            }
        }
        if (!categories.findVisibleByName(userId, req.type(), req.name().trim()).isEmpty()) {
            throw ApiException.conflict("name-taken", "A " + req.type().name().toLowerCase()
                    + " category with this name already exists.");
        }
        Category c = new Category(req.id(), userId, req.name().trim(), req.type());
        c.setParentId(validParent(userId, req.parentId(), req.type(), c.getId()));
        c.setIcon(req.icon());
        c.setColor(req.color());
        return CategoryView.of(categories.saveAndFlush(c));
    }

    @Transactional
    public CategoryView update(UUID userId, UUID id, UpdateCategoryRequest req) {
        Category c = ownedEditable(userId, id);
        if (req.name() != null && !req.name().trim().equalsIgnoreCase(c.getName())) {
            if (!categories.findVisibleByName(userId, c.getType(), req.name().trim()).isEmpty()) {
                throw ApiException.conflict("name-taken", "A category with this name already exists.");
            }
            c.setName(req.name().trim());
        }
        if (req.parentId() != null) {
            c.setParentId(validParent(userId, req.parentId(), c.getType(), c.getId()));
        }
        if (req.icon() != null) {
            c.setIcon(req.icon());
        }
        if (req.color() != null) {
            c.setColor(req.color());
        }
        if (req.archived() != null) {
            c.setArchived(req.archived());
        }
        categories.flush();
        return CategoryView.of(c);
    }

    /** Deletes an unused category of your own; one in use is archived instead. Returns true if deleted. */
    @Transactional
    public boolean delete(UUID userId, UUID id) {
        Category c = ownedEditable(userId, id);
        Integer used = jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM transactions WHERE category_id = ?)
                     + (SELECT count(*) FROM budgets WHERE category_id = ?)
                     + (SELECT count(*) FROM recurring_rules WHERE category_id = ?)
                     + (SELECT count(*) FROM categories WHERE parent_id = ?)
                """, Integer.class, id, id, id, id);
        if (used != null && used > 0) {
            c.setArchived(true);
            return false;
        }
        categories.delete(c);
        return true;
    }

    /** A category the user may use on a transaction of this type, or a 400. */
    public Category usable(UUID userId, UUID id, CategoryType type) {
        Category c = categories.findVisible(userId, id).orElseThrow(() -> new NotFoundException("Category", id));
        if (c.getType() != type) {
            throw ApiException.badRequest("category-type-mismatch",
                    "Category " + c.getName() + " is for " + c.getType().name().toLowerCase() + ", not "
                            + type.name().toLowerCase() + ".");
        }
        if (c.isArchived()) {
            throw ApiException.badRequest("category-archived", "Category " + c.getName() + " is archived.");
        }
        return c;
    }

    /** The category and all of its subcategories. */
    public List<UUID> withDescendants(UUID categoryId) {
        List<UUID> out = new ArrayList<>();
        List<UUID> frontier = List.of(categoryId);
        while (!frontier.isEmpty() && out.size() < 500) {
            out.addAll(frontier);
            List<UUID> next = new ArrayList<>();
            frontier.forEach(id -> next.addAll(categories.findChildIds(id)));
            frontier = next;
        }
        return out;
    }

    public Category visible(UUID userId, UUID id) {
        return categories.findVisible(userId, id).orElseThrow(() -> new NotFoundException("Category", id));
    }

    private Category ownedEditable(UUID userId, UUID id) {
        Category c = visible(userId, id);
        if (c.isSystem()) {
            throw ApiException.forbidden("system-category", "Built-in categories cannot be changed. Create your own.");
        }
        return c;
    }

    private UUID validParent(UUID userId, UUID parentId, CategoryType type, UUID selfId) {
        if (parentId == null) {
            return null;
        }
        if (parentId.equals(selfId) || withDescendants(selfId).contains(parentId)) {
            throw ApiException.badRequest("invalid-parent", "A category cannot be inside itself.");
        }
        Category parent = visible(userId, parentId);
        if (parent.getType() != type) {
            throw ApiException.badRequest("invalid-parent", "The parent category must be the same type.");
        }
        return parent.getId();
    }
}

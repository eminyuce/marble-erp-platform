package com.ozerler.marble.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.web.GridColumnFilterJpql;
import com.ozerler.marble.web.GridColumnFilterSpecifications;
import com.ozerler.marble.web.GridColumnFilters;
import com.ozerler.marble.web.GridFilterCatalog;
import com.ozerler.marble.web.GridFilterLabels;
import com.ozerler.marble.web.GridFilterTypes;
import com.ozerler.marble.web.GridFilterValue;

/**
 * Loads distinct values for a whitelisted grid column, capped for the header-filter list.
 */
@Service
public class GridColumnFilterValuesService extends AbstractService {

    public static final int LIMIT = 100;

    private final EntityManager entityManager;

    public GridColumnFilterValuesService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<GridFilterValue> values(String tableId, String columnKey) {
        return values(tableId, columnKey, null);
    }

    @Transactional(readOnly = true)
    public List<GridFilterValue> values(String tableId, String columnKey, HttpServletRequest request) {
        if (!GridFilterCatalog.allows(tableId, columnKey)) {
            return List.of();
        }
        Class<?> entityType = GridFilterCatalog.entityType(tableId);
        String relative = GridFilterCatalog.aliases(tableId).get(columnKey);
        if (entityType == null || relative == null || !GridColumnFilterJpql.isSafePath(relative)) {
            return List.of();
        }
        Map<String, String> aliases = GridFilterCatalog.aliases(tableId);
        GridColumnFilters active = GridColumnFilters.from(request, aliases, entityType).without(columnKey);
        List<CountedValue> raw = load(entityType, relative, aliases, active);
        return format(entityType, relative, raw);
    }

    private List<CountedValue> load(Class<?> entityType, String relative, Map<String, String> aliases,
                                    GridColumnFilters active) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = builder.createTupleQuery();
        Root<?> root = query.from(entityType);
        Path<?> path = GridColumnFilterSpecifications.resolve(root, relative);
        // Grouping on the entity attribute avoids casting a status enum or a
        // number to String, which made /grid-filter-values fail.
        Expression<Long> count = builder.count(root);
        query.multiselect(path, count);
        query.where(narrowed(builder, root, path, aliases, entityType, active));
        query.groupBy(path);
        query.orderBy(builder.desc(count), builder.asc(path));
        List<Tuple> rows = entityManager.createQuery(query).setMaxResults(LIMIT).getResultList();
        List<CountedValue> values = new ArrayList<>();
        for (Tuple row : rows) {
            Object raw = row.get(0);
            if (raw == null) {
                continue;
            }
            long occurrences = 0L;
            Object counted = row.get(1);
            if (counted instanceof Number number) {
                occurrences = number.longValue();
            }
            values.add(new CountedValue(stringValue(raw), occurrences));
        }
        return values;
    }

    private static Predicate narrowed(CriteriaBuilder builder, Root<?> root, Path<?> path,
                                      Map<String, String> aliases, Class<?> entityType, GridColumnFilters active) {
        Predicate present = builder.isNotNull(path);
        Predicate match = GridColumnFilterSpecifications.match(builder, root, aliases, active, entityType);
        return builder.and(present, match);
    }

    private static String stringValue(Object value) {
        if (value instanceof Enum<?> enumerated) {
            return enumerated.name();
        }
        if (value instanceof LocalDate date) {
            return date.toString();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate().toString();
        }
        if (value instanceof Instant instant) {
            return instant.atZone(GridFilterTypes.ZONE).toLocalDate().toString();
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toLocalDate().toString();
        }
        if (value instanceof ZonedDateTime zoned) {
            return zoned.toLocalDate().toString();
        }
        if (value instanceof Date date) {
            return date.toInstant().atZone(GridFilterTypes.ZONE).toLocalDate().toString();
        }
        return value.toString();
    }

    private List<GridFilterValue> format(Class<?> entityType, String relative, List<CountedValue> raw) {
        List<GridFilterValue> values = new ArrayList<>();
        for (CountedValue item : raw) {
            if (item.value() == null || item.value().isBlank()) {
                continue;
            }
            String label = GridFilterLabels.label(entityType, relative, item.value());
            values.add(new GridFilterValue(item.value(), label, item.count()));
        }
        return List.copyOf(values);
    }

    private record CountedValue(String value, long count) {
    }
}

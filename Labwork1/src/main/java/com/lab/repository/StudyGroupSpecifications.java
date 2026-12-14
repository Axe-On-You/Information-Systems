package com.lab.repository;

import com.lab.model.FormOfEducation;
import com.lab.model.Semester;
import com.lab.model.StudyGroup;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StudyGroupSpecifications {
    private StudyGroupSpecifications() {
    }

    public static Specification<StudyGroup> fromFilters(Map<String, Object> filters) {
        Map<String, Object> values = new LinkedHashMap<>();
        if (filters != null) {
            filters.forEach((field, rawValue) -> {
                String value = rawValue == null ? "" : rawValue.toString();
                if (value.trim().isEmpty()) {
                    return;
                }
                try {
                    values.put(field, switch (field) {
                        case "name", "groupAdmin.name" -> value;
                        case "formOfEducation" -> FormOfEducation.valueOf(value);
                        case "semesterEnum" -> Semester.valueOf(value);
                        default -> throw new IllegalArgumentException("Недопустимое поле фильтра: " + field);
                    });
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Неверный формат фильтра для поля " + field, ex);
                }
            });
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            values.forEach((field, value) -> predicates.add(cb.equal(
                    field.equals("groupAdmin.name")
                            ? root.join("groupAdmin", JoinType.LEFT).get("name")
                            : root.get(field), value)));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}

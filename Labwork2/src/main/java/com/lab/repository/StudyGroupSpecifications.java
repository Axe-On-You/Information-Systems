package com.lab.repository;

import com.lab.model.FormOfEducation;
import com.lab.model.Semester;
import com.lab.model.StudyGroup;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class StudyGroupSpecifications {
    private StudyGroupSpecifications() {}

    public static Specification<StudyGroup> fromFilters(GroupFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.name() != null) {
                predicates.add(cb.equal(root.get("name"), filter.name()));
            }
            if (filter.form() != null) {
                predicates.add(cb.equal(root.get("formOfEducation"), filter.form()));
            }
            if (filter.semester() != null) {
                predicates.add(cb.equal(root.get("semesterEnum"), filter.semester()));
            }
            if (filter.advisor() != null) {
                predicates.add(cb.equal(root.join("groupAdmin", JoinType.LEFT).get("name"), filter.advisor()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public record GroupFilter(String name, FormOfEducation form, Semester semester, String advisor) {
        public static GroupFilter fromParameters(Map<String, String> params) {
            return new GroupFilter(nonEmpty(params.get("name")),
                    enumValue(params, "formOfEducation", FormOfEducation.class),
                    enumValue(params, "semesterEnum", Semester.class),
                    nonEmpty(params.get("groupAdmin.name")));
        }

        private static <E extends Enum<E>> E enumValue(Map<String, String> params, String key, Class<E> type) {
            String value = nonEmpty(params.get(key));
            try {
                return value == null ? null : Enum.valueOf(type, value);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Неверный формат фильтра для поля " + key, ex);
            }
        }

        private static String nonEmpty(String value) {
            return value == null || value.trim().isEmpty() ? null : value;
        }
    }
}

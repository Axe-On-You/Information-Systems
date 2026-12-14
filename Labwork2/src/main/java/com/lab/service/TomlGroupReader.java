package com.lab.service;

import lombok.RequiredArgsConstructor;
import com.lab.model.*;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.dataformat.toml.TomlMapper;

@Component
@RequiredArgsConstructor
public class TomlGroupReader {
    private static final int MAX_GROUPS = 200;
    private final TomlMapper mapper = TomlMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .withCoercionConfig(LogicalType.Integer, config -> config
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .build();

    private final GroupRules rules;
    private final Validator validator;

    public List<ImportRow> read(InputStream input) {
        JsonNode file;
        try {
            file = mapper.readTree(input);
        } catch (JacksonException error) {
            var location = error.getLocation();
            String where = location == null || location.getLineNr() < 1 ? ""
                    : " (строка " + location.getLineNr() + ", столбец " + location.getColumnNr() + ")";
            throw new InvalidImport("Некорректный TOML" + where, error);
        }

        if (file == null || !file.isObject() || file.size() != 1 || !file.path("groups").isArray()) {
            throw new InvalidImport("В файле должен быть один список [[groups]]");
        }
        JsonNode rows = file.path("groups");
        if (rows.isEmpty() || rows.size() > MAX_GROUPS) {
            throw new InvalidImport("Допустимо от 1 до " + MAX_GROUPS + " групп в одном файле");
        }

        List<ImportRow> groups = new ArrayList<>(rows.size());
        Map<GroupRules.NameKey, Integer> names = new HashMap<>();
        Map<GroupRules.AdvisorKey, Integer> advisors = new HashMap<>();
        for (int index = 0; index < rows.size(); index++) {
            int number = index + 1;
            ImportRow row = readGroup(rows.get(index), number);
            StudyGroup group = row.group();
            rejectDuplicate(names.putIfAbsent(rules.nameKey(group), number), number, "name");
            var advisor = rules.advisorKey(group, row.existingAdvisorId());
            if (advisor != null) {
                rejectDuplicate(advisors.putIfAbsent(advisor, number), number, "groupAdminId");
            }
            groups.add(row);
        }
        return groups;
    }

    private ImportRow readGroup(JsonNode row, int number) {
        try {
            if (!row.isObject()) {
                throw new IllegalArgumentException("Ожидается запись группы");
            }
            if (row.has("groupAdmin") && row.has("groupAdminId")) {
                throw new IllegalArgumentException("Укажите либо groupAdmin, либо groupAdminId");
            }
            GroupInput input = mapper.treeToValue(row, GroupInput.class);
            StudyGroup group = input.toEntity();
            validate(group, "");
            if (group.getGroupAdmin() != null) {
                validate(group.getGroupAdmin(), "groupAdmin.");
                Names.requireNonBlank(group.getGroupAdmin().getName(), "groupAdmin.name");
            }
            rules.validateContext(group);
            return new ImportRow(group, input.groupAdminId());
        } catch (JacksonException error) {
            String path = error.getPath().stream()
                    .map(ref -> ref.getPropertyName() == null ? "[" + ref.getIndex() + "]" : ref.getPropertyName())
                    .collect(Collectors.joining("."));
            throw new InvalidImport("Запись " + number + (path.isBlank() ? "" : ", поле " + path)
                    + ": неизвестное поле или неверный тип значения", error);
        } catch (IllegalArgumentException error) {
            throw new InvalidImport("Запись " + number + ": " + error.getMessage(), error);
        }
    }

    private <T> void validate(T value, String prefix) {
        String errors = validator.validate(value).stream()
                .sorted(java.util.Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                .map(violation -> fieldError(prefix, violation))
                .collect(Collectors.joining("; "));
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(errors);
        }
    }

    private String fieldError(String prefix, ConstraintViolation<?> violation) {
        return prefix + violation.getPropertyPath() + ": " + violation.getMessage();
    }

    private void rejectDuplicate(Integer first, int current, String field) {
        if (first != null) {
            throw new InvalidImport("Запись " + current + ", поле " + field
                    + ": конфликт с записью " + first);
        }
    }

    public record PointInput(Long x, Long y) {
        Coordinates toCoordinates() {
            Coordinates coordinates = new Coordinates();
            coordinates.setX(x);
            coordinates.setY(y);
            return coordinates;
        }
    }

    public record LocationInput(Double x, Integer y, String name) {
        Location toEntity() {
            Location location = new Location();
            location.setX(x);
            location.setY(y);
            location.setName(name);
            return location;
        }
    }

    public record AdminInput(String name, Color eyeColor, Color hairColor, LocationInput location,
                             String birthday, Country nationality) {
        Person toEntity() {
            Person person = new Person();
            person.setName(name);
            person.setEyeColor(eyeColor);
            person.setHairColor(hairColor);
            person.setLocation(location == null ? null : location.toEntity());
            try {
                person.setBirthday(birthday == null ? null : LocalDate.parse(birthday));
            } catch (DateTimeParseException error) {
                throw new IllegalArgumentException("groupAdmin.birthday: ожидается дата YYYY-MM-DD", error);
            }
            person.setNationality(nationality);
            return person;
        }
    }

    public record GroupInput(String name, PointInput coordinates, Long studentsCount, Long expelledStudents,
                             Integer transferredStudents, FormOfEducation formOfEducation,
                             Integer shouldBeExpelled, Long averageMark, Semester semesterEnum,
                             Integer admissionYear, String campusCode, AdminInput groupAdmin, Long groupAdminId) {
        StudyGroup toEntity() {
            StudyGroup group = new StudyGroup();
            group.setName(name);
            group.setCoordinates(coordinates == null ? null : coordinates.toCoordinates());
            group.setStudentsCount(studentsCount);
            group.setExpelledStudents(expelledStudents);
            group.setTransferredStudents(transferredStudents);
            group.setFormOfEducation(formOfEducation);
            group.setShouldBeExpelled(shouldBeExpelled);
            group.setAverageMark(averageMark);
            group.setSemesterEnum(semesterEnum);
            group.setAdmissionYear(admissionYear);
            group.setCampusCode(campusCode);
            if (groupAdmin != null) {
                group.setGroupAdmin(groupAdmin.toEntity());
            } else if (groupAdminId != null) {
                if (groupAdminId < 1) {
                    throw new IllegalArgumentException("groupAdminId должен быть положительным");
                }
            }
            return group;
        }
    }

    public record ImportRow(StudyGroup group, Long existingAdvisorId) {}

    public static class InvalidImport extends IllegalArgumentException {
        public InvalidImport(String message) { super(message); }
        public InvalidImport(String message, Throwable cause) { super(message, cause); }
    }
}

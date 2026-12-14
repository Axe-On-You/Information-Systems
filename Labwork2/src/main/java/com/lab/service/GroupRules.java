package com.lab.service;

import com.lab.model.FormOfEducation;
import com.lab.model.Semester;
import com.lab.model.StudyGroup;
import com.lab.repository.StudyGroupDao;
import lombok.RequiredArgsConstructor;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GroupRules {
    private final StudyGroupDao groups;

    public void validateContext(StudyGroup group) {
        Names.requireNonBlank(group.getName(), "name");
        Integer year = group.getAdmissionYear();
        if (year == null || year < 1900 || year > 2200) {
            throw new IllegalArgumentException("Год набора должен быть от 1900 до 2200");
        }
        if (group.getSemesterEnum() == null || group.getFormOfEducation() == null) {
            throw new IllegalArgumentException("Укажите семестр и форму обучения");
        }
        String campus = group.getCampusCode();
        if (group.getFormOfEducation() == FormOfEducation.DISTANCE_EDUCATION) {
            group.setCampusCode(null);
        } else {
            if (campus == null || !campus.strip().matches("[A-Za-z0-9-]{1,24}")) {
                throw new IllegalArgumentException("Код кампуса должен содержать 1–24 латинские буквы, цифры или дефисы");
            }
            group.setCampusCode(campus.strip().toUpperCase(Locale.ROOT));
        }
    }

    public NameKey nameKey(StudyGroup group) {
        return new NameKey(group.getAdmissionYear(), group.getSemesterEnum(), group.getFormOfEducation(),
                group.getCampusCode(), Names.normalize(group.getName()));
    }

    public AdvisorKey advisorKey(StudyGroup group, Long personId) {
        if (group.getFormOfEducation() != FormOfEducation.FULL_TIME_EDUCATION
                || group.getSemesterEnum() != Semester.EIGHTH
                || personId == null) {
            return null;
        }
        return new AdvisorKey(group.getAdmissionYear(), personId);
    }

    public void verifyAvailable(StudyGroup group, Long excludeId) {
        NameKey key = nameKey(group);
        var candidates = groups.findNameCandidates(key.year(), key.semester(), key.form());
        for (var candidate : candidates) {
            boolean sameCampus = key.form() == FormOfEducation.DISTANCE_EDUCATION
                    || Objects.equals(key.campus(), candidate.campusCode());
            if (!Objects.equals(excludeId, candidate.id()) && sameCampus
                    && key.name().equals(Names.normalize(candidate.name()))) {
                throw new GroupConflict("В этом наборе уже есть группа с таким названием");
            }
        }

        AdvisorKey advisor = advisorKey(group, group.getGroupAdmin() == null ? null : group.getGroupAdmin().getId());
        if (advisor != null && groups.countAdvisorConflicts(advisor.year(), Semester.EIGHTH,
                FormOfEducation.FULL_TIME_EDUCATION, advisor.personId(), excludeId == null ? 0L : excludeId) > 0) {
            throw new GroupConflict("Ответственный уже назначен на очную группу восьмого семестра этого набора");
        }
    }

    public record NameKey(int year, Semester semester, FormOfEducation form, String campus, String name) {}
    public record AdvisorKey(int year, long personId) {}

    public static class GroupConflict extends IllegalStateException {
        public GroupConflict(String message) {
            super(message);
        }
    }
}

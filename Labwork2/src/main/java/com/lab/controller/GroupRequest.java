package com.lab.controller;

import com.lab.model.Coordinates;
import com.lab.model.FormOfEducation;
import com.lab.model.Semester;
import com.lab.model.StudyGroup;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

public record GroupRequest(Long id, Long version, LocalDateTime creationDate, @NotBlank String name,
                           @Valid @NotNull Point coordinates, @Positive Long studentsCount,
                           @NotNull @Positive Long expelledStudents, @Positive Integer transferredStudents,
                           FormOfEducation formOfEducation, @NotNull @Positive Integer shouldBeExpelled,
                           @NotNull @Positive Long averageMark, Semester semesterEnum, Integer admissionYear,
                           String campusCode, @Valid Advisor groupAdmin) {

    StudyGroup toGroup() {
        var group = new StudyGroup();
        var point = new Coordinates();
        point.setX(coordinates.x());
        point.setY(coordinates.y());
        group.setCoordinates(point);
        group.setName(name);
        group.setStudentsCount(studentsCount);
        group.setExpelledStudents(expelledStudents);
        group.setTransferredStudents(transferredStudents);
        group.setFormOfEducation(formOfEducation);
        group.setShouldBeExpelled(shouldBeExpelled);
        group.setAverageMark(averageMark);
        group.setSemesterEnum(semesterEnum);
        group.setAdmissionYear(admissionYear);
        group.setCampusCode(campusCode);
        return group;
    }

    Long advisorId() {
        return groupAdmin == null ? null : groupAdmin.id();
    }

    public record Point(Long id, @NotNull Long x, @NotNull Long y) {}
    public record Advisor(@NotNull @Positive Long id) {}
}

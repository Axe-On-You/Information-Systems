package com.lab.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.NoArgsConstructor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "study_group")
public class StudyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Positive(message = "ID must be greater than 0")
    @Column(
            name = "id",
            nullable = false,
            unique = true,
            options = "CHECK (id > 0)"
    )
    @Setter(AccessLevel.NONE)
    private Long id;

    @NotBlank(message = "Name cannot be null or empty")
    @Column(
            name = "name",
            nullable = false,
            options = "CHECK (btrim(name) <> '')"
    )
    private String name;

    @Valid
    @NotNull(message = "Coordinates cannot be null")
    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "coordinates_id", nullable = false)
    private Coordinates coordinates;

    @Column(
            name = "creation_date",
            nullable = false,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private LocalDateTime creationDate;

    @Positive(message = "Students count must be greater than 0")
    @Column(
            name = "students_count",
            options = "CHECK (students_count > 0)"
    )
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long studentsCount;

    @NotNull(message = "Expelled students cannot be null")
    @Positive(message = "Expelled students must be greater than 0")
    @Column(
            name = "expelled_students",
            nullable = false,
            options = "CHECK (expelled_students > 0)"
    )
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long expelledStudents;

    @Positive(message = "Transferred students must be greater than 0")
    @Column(
            name = "transferred_students",
            options = "CHECK (transferred_students > 0)"
    )
    private Integer transferredStudents;

    @Enumerated(EnumType.STRING)
    @Column(name = "form_of_education")
    private FormOfEducation formOfEducation;

    @NotNull(message = "Should be expelled cannot be null")
    @Positive(message = "Should be expelled must be greater than 0")
    @Column(
            name = "should_be_expelled",
            nullable = false,
            options = "CHECK (should_be_expelled > 0)"
    )
    private Integer shouldBeExpelled;

    @NotNull(message = "Average mark cannot be null")
    @Positive(message = "Average mark must be greater than 0")
    @Column(
            name = "average_mark",
            nullable = false,
            options = "CHECK (average_mark > 0)"
    )
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long averageMark;

    @Enumerated(EnumType.STRING)
    @Column(name = "semester_enum")
    private Semester semesterEnum;

    @ManyToOne
    @JoinColumn(name = "group_admin_id")
    private Person groupAdmin;

    @Version
    @Column(name = "row_version")
    @Setter(AccessLevel.NONE)
    private Long version;

    @Column(name = "admission_year")
    private Integer admissionYear;

    @Column(name = "campus_code", length = 24)
    private String campusCode;

    @PrePersist
    protected void onCreate() {
        if (creationDate == null) {
            creationDate = LocalDateTime.now();
        }
    }

}

package com.lab.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.NotNull;
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "coordinates")
public class Coordinates {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @NotNull(message = "X coordinate cannot be null")
    @Column(name = "x", nullable = false)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long x;

    @NotNull(message = "Y coordinate cannot be null")
    @Column(name = "y", nullable = false)
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long y;

}

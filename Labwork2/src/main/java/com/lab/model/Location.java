package com.lab.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.NotNull;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "location")
public class Location {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @NotNull(message = "Location X cannot be null")
    @Column(name = "x", nullable = false)
    private Double x;

    @NotNull(message = "Location Y cannot be null")
    @Column(name = "y", nullable = false)
    private Integer y;

    @NotNull(message = "Location name cannot be null")
    @Column(name = "name", nullable = false)
    private String name;

}

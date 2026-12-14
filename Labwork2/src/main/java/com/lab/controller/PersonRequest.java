package com.lab.controller;

import com.lab.model.Color;
import com.lab.model.Country;
import com.lab.model.Location;
import com.lab.model.Person;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record PersonRequest(Long id, @NotBlank String name, Color eyeColor, @NotNull Color hairColor,
                            @Valid Place location, @NotNull LocalDate birthday, Country nationality) {
    Person toPerson() {
        var person = new Person();
        person.setName(name);
        person.setEyeColor(eyeColor);
        person.setHairColor(hairColor);
        person.setBirthday(birthday);
        person.setNationality(nationality);
        if (location != null) {
            var place = new Location();
            place.setX(location.x());
            place.setY(location.y());
            place.setName(location.name());
            person.setLocation(place);
        }
        return person;
    }

    public record Place(Long id, @NotNull Double x, @NotNull Integer y, @NotNull String name) {}
}

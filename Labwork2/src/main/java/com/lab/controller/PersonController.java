package com.lab.controller;

import lombok.RequiredArgsConstructor;
import com.lab.model.Person;
import com.lab.service.PersonService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/persons")
@RequiredArgsConstructor
public class PersonController {

    private final PersonService personService;

    @GetMapping
    public List<Person> getAll() {
        return personService.findAll();
    }

    @GetMapping("/{id}")
    public Person getById(@PathVariable("id") Long id) {
        return personService.findById(id);
    }

    @PostMapping
    public Person create(@Valid @RequestBody PersonRequest person) {
        if (person.id() != null || (person.location() != null && person.location().id() != null)) {
            throw new IllegalArgumentException("Для нового администратора и его локации ID назначает база данных");
        }
        return personService.save(person.toPerson());
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable("id") Long id) {
        personService.delete(id);
    }
}
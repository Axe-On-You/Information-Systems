package com.lab.service;

import lombok.RequiredArgsConstructor;
import com.lab.model.Person;
import com.lab.repository.PersonDao;
import com.lab.repository.StudyGroupDao;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PersonServiceImpl implements PersonService {

    private final PersonDao personDao;
    private final StudyGroupDao studyGroupDao;
    private final SseService sseService;

    @Override
    @Transactional
    public Person save(Person person) {
        Names.requireNonBlank(person.getName(), "name");
        Person saved = personDao.save(person);
        sseService.notifyAfterCommit();
        return saved;
    }

    @Override
    public Person findById(Long id) {
        return personDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Администратор не найден"));
    }

    @Override
    public List<Person> findAll() {
        return personDao.findAll();
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Person person = findById(id);
        if (studyGroupDao.existsByGroupAdmin_Id(id)) {
            throw new LinkedPersonConflict(
                    "Нельзя удалить администратора: он связан с учебной группой"
            );
        }

        personDao.delete(person);
        sseService.notifyAfterCommit();
    }
    public static class LinkedPersonConflict extends IllegalStateException {
        public LinkedPersonConflict(String message) {
            super(message);
        }
    }
}

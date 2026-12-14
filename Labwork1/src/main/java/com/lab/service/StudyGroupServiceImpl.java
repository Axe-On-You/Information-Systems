package com.lab.service;

import com.lab.model.Person;
import com.lab.model.StudyGroup;
import com.lab.repository.PersonDao;
import com.lab.repository.StudyGroupDao;
import com.lab.repository.StudyGroupSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class StudyGroupServiceImpl implements StudyGroupService {

    private final StudyGroupDao studyGroupDao;
    private final PersonDao personDao;
    private final SseService sseService;

    @Autowired
    public StudyGroupServiceImpl(
            StudyGroupDao studyGroupDao,
            PersonDao personDao,
            SseService sseService
    ) {
        this.studyGroupDao = studyGroupDao;
        this.personDao = personDao;
        this.sseService = sseService;
    }

    @Override
    @Transactional
    public StudyGroup save(StudyGroup studyGroup) {
        if (studyGroup.getGroupAdmin() != null && studyGroup.getGroupAdmin().getId() != null) {
            studyGroup.setGroupAdmin(requireAdmin(studyGroup.getGroupAdmin().getId()));
        }

        StudyGroup saved = studyGroupDao.save(studyGroup);
        sseService.notifyAfterCommit();
        return saved;
    }

    @Override
    @Transactional
    public StudyGroup update(StudyGroup updatedGroup) {
        StudyGroup existing = findById(updatedGroup.getId());

        existing.setName(updatedGroup.getName());
        existing.getCoordinates().setX(updatedGroup.getCoordinates().getX());
        existing.getCoordinates().setY(updatedGroup.getCoordinates().getY());
        existing.setStudentsCount(updatedGroup.getStudentsCount());
        existing.setExpelledStudents(updatedGroup.getExpelledStudents());
        existing.setTransferredStudents(updatedGroup.getTransferredStudents());
        existing.setFormOfEducation(updatedGroup.getFormOfEducation());
        existing.setShouldBeExpelled(updatedGroup.getShouldBeExpelled());
        existing.setAverageMark(updatedGroup.getAverageMark());
        existing.setSemesterEnum(updatedGroup.getSemesterEnum());

        if (updatedGroup.getGroupAdmin() != null && updatedGroup.getGroupAdmin().getId() != null) {
            existing.setGroupAdmin(requireAdmin(updatedGroup.getGroupAdmin().getId()));
        } else {
            existing.setGroupAdmin(null);
        }

        sseService.notifyAfterCommit();
        return existing;
    }

    @Override
    public StudyGroup findById(Long id) {
        return studyGroupDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Группа не найдена"));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        studyGroupDao.delete(findById(id));
        sseService.notifyAfterCommit();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StudyGroup> findAll(
            Map<String, Object> filters,
            int page,
            int size,
            String sortBy,
            boolean asc
    ) {
        String sortField = sortBy == null || sortBy.isBlank() ? "id" : sortBy;
        Sort sort = Sort.by(asc ? Sort.Direction.ASC : Sort.Direction.DESC, sortField);
        if (!sortField.equals("id")) {
            sort = sort.and(Sort.by("id"));
        }
        return studyGroupDao.findAll(
                StudyGroupSpecifications.fromFilters(filters),
                PageRequest.of(page - 1, size, sort));
    }

    @Override
    @Transactional(readOnly = true)
    public long countByGroupAdmin(Long personId) {
        return studyGroupDao.countByGroupAdmin_Id(personId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countByShouldBeExpelledGreaterThan(int value) {
        return studyGroupDao.countByShouldBeExpelledGreaterThan(value);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudyGroup> findByGroupAdminLessThan(Long personId) {
        Person admin = requireAdmin(personId);

        return studyGroupDao.findAll(Sort.by("id")).stream()
                .filter(group -> group.getGroupAdmin() != null && group.getGroupAdmin().compareTo(admin) < 0)
                .toList();
    }

    @Override
    @Transactional
    public void expelAllStudents(Long groupId) {
        StudyGroup group = lockGroup(groupId);
        Long currentStudents = group.getStudentsCount();

        if (currentStudents != null) {
            group.setExpelledStudents(group.getExpelledStudents() + currentStudents);
            group.setStudentsCount(null);
            sseService.notifyAfterCommit();
        }
    }

    @Override
    @Transactional
    public void transferStudents(Long sourceGroupId, Long targetGroupId) {
        if (sourceGroupId.equals(targetGroupId)) {
            throw new IllegalArgumentException(
                    "Нельзя перевести студентов в ту же самую группу"
            );
        }

        // Acquire locks in the same order for transfers in either direction.
        StudyGroup first = lockGroup(Math.min(sourceGroupId, targetGroupId));
        StudyGroup second = lockGroup(Math.max(sourceGroupId, targetGroupId));
        boolean sourceFirst = sourceGroupId < targetGroupId;
        StudyGroup sourceGroup = sourceFirst ? first : second;
        StudyGroup targetGroup = sourceFirst ? second : first;
        Long sourceStudents = sourceGroup.getStudentsCount();

        if (sourceStudents != null) {
            Long targetStudents = targetGroup.getStudentsCount();
            targetGroup.setStudentsCount(
                    targetStudents == null
                            ? sourceStudents
                            : targetStudents + sourceStudents
            );
            sourceGroup.setStudentsCount(null);

            sseService.notifyAfterCommit();
        }
    }

    private Person requireAdmin(Long id) {
        return personDao.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Администратор не найден"));
    }

    private StudyGroup lockGroup(Long id) {
        return studyGroupDao.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Группа не найдена"));
    }
}

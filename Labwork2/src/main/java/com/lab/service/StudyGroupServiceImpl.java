package com.lab.service;

import lombok.RequiredArgsConstructor;
import com.lab.model.Person;
import com.lab.model.StudyGroup;
import com.lab.repository.PersonDao;
import com.lab.repository.StudyGroupDao;
import com.lab.repository.GroupWriteLock;
import com.lab.repository.StudyGroupSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import com.lab.repository.StudyGroupSpecifications.GroupFilter;

@Service
@RequiredArgsConstructor
public class StudyGroupServiceImpl implements StudyGroupService {

    private final StudyGroupDao studyGroupDao;
    private final PersonDao personDao;
    private final SseService sseService;
    private final GroupRules rules;
    private final GroupWriteLock writeLock;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public StudyGroup save(StudyGroup studyGroup, Long advisorId) {
        writeLock.acquire();
        rules.validateContext(studyGroup);
        studyGroup.setGroupAdmin(advisorId == null ? null : requireAdmin(advisorId));
        rules.verifyAvailable(studyGroup, null);
        StudyGroup saved = studyGroupDao.save(studyGroup);
        sseService.notifyAfterCommit();
        return saved;
    }

    @Override
    @Transactional
    public StudyGroup update(Long id, Long version, StudyGroup updatedGroup, Long advisorId) {
        writeLock.acquire();
        StudyGroup existing = lockGroup(id);
        requireVersion(existing, version);
        rules.validateContext(updatedGroup);
        updatedGroup.setGroupAdmin(advisorId == null ? null : requireAdmin(advisorId));
        rules.verifyAvailable(updatedGroup, existing.getId());

        applyChanges(existing, updatedGroup);
        // A coordinates-only edit must invalidate a form that already holds this group's version.
        em.lock(existing, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        em.flush();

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
    public void delete(Long id, Long version) {
        writeLock.acquire();
        StudyGroup group = lockGroup(id);
        requireVersion(group, version);
        studyGroupDao.delete(group);
        sseService.notifyAfterCommit();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StudyGroup> findAll(
            GroupFilter filters,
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

        return studyGroupDao.findByGroupAdminIsNotNullOrderByIdAsc().stream()
                .filter(group -> group.getGroupAdmin().compareTo(admin) < 0)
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

    private void requireVersion(StudyGroup group, Long submitted) {
        if (submitted == null) {
            throw new IllegalArgumentException("Для операции необходима версия группы");
        }
        if (!submitted.equals(group.getVersion())) {
            throw new GroupRules.GroupConflict("Группа уже изменилась. Обновите данные и повторите операцию");
        }
    }

    private void applyChanges(StudyGroup existing, StudyGroup updatedGroup) {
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

        existing.setGroupAdmin(updatedGroup.getGroupAdmin());
        existing.setAdmissionYear(updatedGroup.getAdmissionYear());
        existing.setCampusCode(updatedGroup.getCampusCode());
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

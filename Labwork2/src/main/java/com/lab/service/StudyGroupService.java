package com.lab.service;

import com.lab.model.StudyGroup;
import org.springframework.data.domain.Page;

import java.util.List;
import com.lab.repository.StudyGroupSpecifications.GroupFilter;

public interface StudyGroupService {
    StudyGroup save(StudyGroup studyGroup, Long advisorId);
    StudyGroup findById(Long id);
    StudyGroup update(Long id, Long version, StudyGroup studyGroup, Long advisorId);
    void delete(Long id, Long version);

    Page<StudyGroup> findAll(GroupFilter filters, int page, int size, String sortBy, boolean asc);

    long countByGroupAdmin(Long personId);
    long countByShouldBeExpelledGreaterThan(int value);
    List<StudyGroup> findByGroupAdminLessThan(Long personId);

    void expelAllStudents(Long groupId);
    void transferStudents(Long sourceGroupId, Long targetGroupId);
}
package com.lab.repository;

import com.lab.model.StudyGroup;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface StudyGroupDao
        extends JpaRepository<StudyGroup, Long>, JpaSpecificationExecutor<StudyGroup> {
    long countByGroupAdmin_Id(Long personId);
    long countByShouldBeExpelledGreaterThan(int threshold);
    boolean existsByGroupAdmin_Id(Long personId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudyGroup> findLockedById(Long id);
}

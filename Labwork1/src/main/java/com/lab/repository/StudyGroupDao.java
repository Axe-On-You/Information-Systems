package com.lab.repository;

import com.lab.model.StudyGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StudyGroupDao
        extends JpaRepository<StudyGroup, Long>, JpaSpecificationExecutor<StudyGroup> {
}

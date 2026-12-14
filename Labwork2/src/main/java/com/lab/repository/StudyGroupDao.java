package com.lab.repository;

import com.lab.model.StudyGroup;
import com.lab.model.FormOfEducation;
import com.lab.model.Semester;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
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

    List<StudyGroup> findByGroupAdminIsNotNullOrderByIdAsc();

    @Query("""
            select new com.lab.repository.GroupNameCandidate(g.id, g.name, g.campusCode)
            from StudyGroup g
            where g.admissionYear = :year and g.semesterEnum = :semester and g.formOfEducation = :form
            """)
    List<GroupNameCandidate> findNameCandidates(@Param("year") int year, @Param("semester") Semester semester,
                                                @Param("form") FormOfEducation form);

    @Query("""
            select count(g) from StudyGroup g
            where g.admissionYear = :year and g.semesterEnum = :semester and g.formOfEducation = :form
              and g.groupAdmin.id = :personId and g.id <> :excludeId
            """)
    long countAdvisorConflicts(@Param("year") int year, @Param("semester") Semester semester,
                              @Param("form") FormOfEducation form, @Param("personId") long personId,
                              @Param("excludeId") long excludeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudyGroup> findLockedById(Long id);
}

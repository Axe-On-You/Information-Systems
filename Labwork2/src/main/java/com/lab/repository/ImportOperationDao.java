package com.lab.repository;

import com.lab.model.ImportOperation;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportOperationDao extends JpaRepository<ImportOperation, Long> {
    Optional<ImportOperation> findByIdAndAccountName(Long id, String accountName);
    Page<ImportOperation> findByAccountName(String accountName, Pageable pageable);
}

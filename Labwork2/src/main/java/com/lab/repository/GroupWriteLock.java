package com.lab.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class GroupWriteLock {
    private static final int LOCK_NAMESPACE = 143037295;
    private static final int GROUP_RULES_LOCK = 2;

    @PersistenceContext
    private EntityManager em;

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire() {
        // Keep the shared application key fixed across instances and hold it through commit.
        Object isolation = em.createNativeQuery(
                "select current_setting('transaction_isolation') from pg_advisory_xact_lock(?1, ?2)")
                .setParameter(1, LOCK_NAMESPACE)
                .setParameter(2, GROUP_RULES_LOCK)
                .getSingleResult();
        if (!"read committed".equals(isolation)) {
            throw new org.springframework.transaction.IllegalTransactionStateException(
                    "Проверка уникальности требует isolation READ COMMITTED");
        }
    }
}

package com.lab.service;

import lombok.RequiredArgsConstructor;
import com.lab.model.ImportOperation;
import com.lab.model.Person;
import com.lab.model.StudyGroup;
import com.lab.repository.ImportOperationDao;
import com.lab.repository.PersonDao;
import com.lab.repository.StudyGroupDao;
import com.lab.repository.GroupWriteLock;
import java.sql.SQLException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ImportTransactions {
    private final ImportOperationDao operations;
    private final StudyGroupDao groups;
    private final PersonDao people;
    private final GroupRules rules;
    private final GroupWriteLock writeLock;
    private final SseService events;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long start(String account) {
        return operations.saveAndFlush(new ImportOperation(account)).getId();
    }

    @Transactional
    public void store(long operationId, List<TomlGroupReader.ImportRow> batch) {
        writeLock.acquire();
        int number = 0;
        for (var row : batch) {
            StudyGroup group = row.group();
            number++;
            try {
                Person admin = group.getGroupAdmin();
                if (row.existingAdvisorId() != null) {
                    group.setGroupAdmin(people.findById(row.existingAdvisorId()).orElseThrow(
                            () -> new IllegalArgumentException("Ответственный с таким ID не найден")));
                }
                rules.verifyAvailable(group, null);
                if (admin != null) {
                    group.setGroupAdmin(people.save(admin));
                }
                groups.saveAndFlush(group);
            } catch (IllegalArgumentException | GroupRules.GroupConflict error) {
                throw new ImportRowException(number, error.getMessage(), error);
            } catch (DataIntegrityViolationException error) {
                throw new ImportRowException(number, "PostgreSQL не сохранил запись", error);
            } catch (JpaSystemException error) {
                if (isIntegrityViolation(error)) {
                    throw new ImportRowException(number, "PostgreSQL не сохранил запись", error);
                }
                throw error;
            }
        }
        operations.findById(operationId).orElseThrow().succeed(batch.size());
        events.notifyAfterCommit();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(long operationId, String message) {
        var operation = operations.findById(operationId).orElseThrow();
        operation.fail(message);
    }

    private static boolean isIntegrityViolation(JpaSystemException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null
                    && sql.getSQLState().startsWith("23")) {
                return true;
            }
        }
        return false;
    }

    public static class ImportRowException extends RuntimeException {
        ImportRowException(int number, String detail, Throwable cause) {
            super("Запись " + number + ": " + detail, cause);
        }
    }
}

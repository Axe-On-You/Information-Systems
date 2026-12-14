package com.lab.service;

import lombok.RequiredArgsConstructor;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.lab.model.ImportOperation;
import com.lab.repository.ImportOperationDao;
import jakarta.persistence.EntityNotFoundException;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ImportService {
    private static final Logger LOG = LoggerFactory.getLogger(ImportService.class);
    private static final String STORAGE_FAILURE = "Импорт не завершился из-за ошибки сохранения";
    private final TomlGroupReader reader;
    private final ImportTransactions transactions;
    private final ImportOperationDao history;

    public Submission run(String account, MultipartFile upload) {
        long id = transactions.start(account);
        boolean internalFailure = false;
        try {
            if (upload.isEmpty()) {
                throw new TomlGroupReader.InvalidImport("Файл пуст");
            }
            // Read/close the upload before opening the data transaction.
            var batch = read(upload);
            transactions.store(id, batch);
        } catch (TomlGroupReader.InvalidImport | ImportTransactions.ImportRowException error) {
            LOG.info("Import {} failed", id, error);
            recordFailure(id, error.getMessage());
        } catch (RuntimeException error) {
            internalFailure = true;
            LOG.error("Import {} failed", id, error);
            transactions.fail(id, STORAGE_FAILURE);
        }
        return new Submission(find(id, account, false), internalFailure);
    }

    private void recordFailure(long id, String detail) {
        try {
            transactions.fail(id, detail.replace(String.valueOf((char) 0), "\\u0000"));
        } catch (RuntimeException historyError) {
            LOG.warn("Cannot save detailed failure for import {}", id, historyError);
            transactions.fail(id, STORAGE_FAILURE);
        }
    }

    private List<TomlGroupReader.ImportRow> read(MultipartFile upload) {
        try (var stream = upload.getInputStream()) {
            return reader.read(stream);
        } catch (IOException error) {
            throw new TomlGroupReader.InvalidImport("Не удалось прочитать файл", error);
        }
    }

    public ImportResult find(long id, String account, boolean admin) {
        return (admin ? history.findById(id) : history.findByIdAndAccountName(id, account))
                .map(ImportResult::from)
                .orElseThrow(() -> new EntityNotFoundException("Операция импорта не найдена"));
    }

    public ImportPage list(String account, boolean admin, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Номер страницы должен быть неотрицательным");
        }
        var pageable = PageRequest.of(page, 25, Sort.by(Sort.Direction.DESC, "id"));
        var result = admin ? history.findAll(pageable) : history.findByAccountName(account, pageable);
        return new ImportPage(result.map(ImportResult::from).getContent(), result.getTotalElements(), result.hasNext());
    }

    public record Submission(ImportResult result, boolean internalFailure) {}

    public record ImportPage(List<ImportResult> data, long total, boolean hasNext) {}

    public record ImportResult(long id, String username, ImportOperation.Status status,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Integer addedCount,
                               String detail, Instant startedAt) {
        static ImportResult from(ImportOperation row) {
            return new ImportResult(row.getId(), row.getAccountName(), row.getStatus(),
                    row.getAddedCount(), row.getDetail(), row.getStartedAt());
        }
    }
}

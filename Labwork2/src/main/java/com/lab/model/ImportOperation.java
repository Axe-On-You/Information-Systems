package com.lab.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "import_operation")
public class ImportOperation {
    private static final int DETAIL_LIMIT = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_name", nullable = false)
    private String accountName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "added_count")
    private Integer addedCount;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(length = DETAIL_LIMIT)
    private String detail;

    public ImportOperation(String accountName) {
        this.accountName = accountName;
        status = Status.PROCESSING;
        startedAt = Instant.now();
    }

    public void succeed(int count) {
        if (status != Status.PROCESSING || count <= 0) {
            throw new IllegalStateException("Успех импорта требует активной операции и сохранённых групп");
        }
        status = Status.SUCCESS;
        addedCount = count;
    }

    public void fail(String message) {
        if (status != Status.PROCESSING) {
            return;
        }
        status = Status.FAILED;
        int characters = Math.min(DETAIL_LIMIT, message.codePointCount(0, message.length()));
        detail = message.substring(0, message.offsetByCodePoints(0, characters));
    }

    public enum Status { PROCESSING, SUCCESS, FAILED }
}

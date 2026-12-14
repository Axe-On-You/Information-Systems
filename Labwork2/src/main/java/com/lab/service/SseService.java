package com.lab.service;

import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class SseService {

    private static final Logger log = LoggerFactory.getLogger(SseService.class);
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter createEmitter() throws IOException {
        SseEmitter emitter = new SseEmitter(-1L);
        emitters.add(emitter);

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(error -> emitters.remove(emitter));

        try {
            emitter.send(SseEmitter.event().comment("connected"));
            return emitter;
        } catch (IOException | RuntimeException error) {
            emitters.remove(emitter);
            throw error;
        }
    }

    public void notifyAfterCommit() {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notifyClients();
                }
            });
        } else {
            throw new IllegalStateException("Уведомление об изменении требует транзакции");
        }
    }

    private void notifyClients() {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(
                        SseEmitter.event()
                                .name("update")
                                .data("Data changed")
                );
            } catch (IOException | RuntimeException error) {
                emitters.remove(emitter);
                log.debug("SSE listener disconnected", error);
            }
        }
    }
}

package com.petpass.api.domain.util;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Limite de tentativas por chave numa janela deslizante, em memória (vale para uma instância da API;
 * com várias instâncias, trocar por um contador compartilhado).
 */
public class TentativasLimiter {

    private static final int LIMITE_DE_CHAVES = 10_000;

    private final int maximo;
    private final long janelaMs;
    private final Clock clock;
    private final ConcurrentMap<String, Deque<Long>> tentativas = new ConcurrentHashMap<>();

    public TentativasLimiter(int maximo, Duration janela, Clock clock) {
        this.maximo = maximo;
        this.janelaMs = janela.toMillis();
        this.clock = clock;
    }

    /** true se a tentativa é permitida (e já a registra); false se passou do limite. */
    public boolean permitir(String chave) {
        long agora = clock.millis();
        if (tentativas.size() > LIMITE_DE_CHAVES) {
            tentativas.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    Long ultima = e.getValue().peekLast();
                    return ultima == null || agora - ultima >= janelaMs;
                }
            });
        }
        Deque<Long> fila = tentativas.computeIfAbsent(chave, k -> new ArrayDeque<>());
        synchronized (fila) {
            while (!fila.isEmpty() && agora - fila.peekFirst() >= janelaMs) {
                fila.pollFirst();
            }
            if (fila.size() >= maximo) {
                return false;
            }
            fila.addLast(agora);
            return true;
        }
    }
}

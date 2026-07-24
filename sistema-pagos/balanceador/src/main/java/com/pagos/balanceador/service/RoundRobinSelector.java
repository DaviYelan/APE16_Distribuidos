package com.pagos.balanceador.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

import com.pagos.common.db.EstadoNodoRepository;

@Service
public class RoundRobinSelector {

    private final EstadoNodoRepository repo;
    private final AtomicInteger rrIndex = new AtomicInteger(0);

    public RoundRobinSelector(EstadoNodoRepository repo) {
        this.repo = repo;
    }

    public Map<String, Object> siguiente() {
        List<Map<String, Object>> online = repo.findOnline();
        if (online.isEmpty()) {
            return null;
        }
        int index = Math.abs(rrIndex.getAndIncrement() % online.size());
        return online.get(index);
    }
}

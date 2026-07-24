package com.pagos.common.db;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CircuitLogRepository {

    private final JdbcTemplate jdbc;

    public CircuitLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void registrar(String estado, String descripcion) {
        jdbc.update(
            "INSERT INTO circuit_log (estado, fecha, descripcion) VALUES (?, datetime('now'), ?)",
            estado, descripcion);
    }
}

package com.pagos.balanceador;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class NodosInit implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    public NodosInit(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM estado_nodos", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String sql = "INSERT INTO estado_nodos (nombre, host, puerto, estado, ultima_revision) VALUES (?, ?, ?, 'ONLINE', datetime('now'))";
        jdbc.update(sql, "Pagos1", "localhost", 9001);
        jdbc.update(sql, "Pagos2", "localhost", 9002);
        jdbc.update(sql, "Pagos3", "localhost", 9003);
        System.out.println("[Balanceador] Precargados 3 backends en estado ONLINE");
    }
}

package com.pagos.common.db;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EstadoNodoRepository {

    private final JdbcTemplate jdbc;

    public EstadoNodoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> findAll() {
        return jdbc.queryForList("SELECT id, nombre, host, puerto, estado FROM estado_nodos");
    }

    public List<Map<String, Object>> findOnline() {
        return jdbc.queryForList(
            "SELECT id, nombre, host, puerto, estado FROM estado_nodos WHERE estado = 'ONLINE'");
    }

    public Map<String, Object> findByPuerto(int puerto) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT id FROM estado_nodos WHERE puerto = ?", puerto);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void updateEstado(int id, String estado) {
        jdbc.update(
            "UPDATE estado_nodos SET estado = ?, ultima_revision = datetime('now') WHERE id = ?",
            estado, id);
    }
}

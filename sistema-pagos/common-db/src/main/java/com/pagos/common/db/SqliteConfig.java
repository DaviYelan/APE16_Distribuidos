package com.pagos.common.db;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@Configuration
public class SqliteConfig {

    @Value("${app.db.name:nodos.db}")
    private String dbName;

    @Bean
    public DataSource dataSource() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.sqlite.JDBC");
        ds.setUrl("jdbc:sqlite:" + dbName);
        ds.setUsername("");
        ds.setPassword("");
        return ds;
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("PRAGMA journal_mode=WAL");
        initSchema(jdbc);
        return jdbc;
    }

    private void initSchema(JdbcTemplate jdbc) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS estado_nodos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL,
                host TEXT NOT NULL,
                puerto INTEGER NOT NULL,
                estado TEXT NOT NULL,
                ultima_revision TEXT NOT NULL
            )
        """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS circuit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                estado TEXT NOT NULL,
                fecha TEXT NOT NULL,
                descripcion TEXT
            )
        """);
    }
}

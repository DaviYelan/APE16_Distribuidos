CREATE TABLE IF NOT EXISTS estado_nodos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL,
    host TEXT NOT NULL,
    puerto INTEGER NOT NULL,
    estado TEXT NOT NULL,
    ultima_revision TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS circuit_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    estado TEXT NOT NULL,
    fecha TEXT NOT NULL,
    descripcion TEXT
);

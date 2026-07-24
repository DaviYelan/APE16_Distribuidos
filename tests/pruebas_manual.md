# Pruebas Manuales — Guías 015 y 016 (Red física real con switch LS1005G)

> Sustituir `IP_ORQ`, `IP_BAL`, `IP_BE1`, `IP_BE2`, `IP_BE3` por las IPs reales de `config/red.py`.
> Todos los comandos `curl` se ejecutan desde **cualquier laptop** del grupo conectada al switch.

---

## 0. Verificación previa de conectividad física

```bash
# Cada integrante debe verificar que puede hacer ping a todas las demás laptops
ping -c 4 192.168.1.11    # Orquestador
ping -c 4 192.168.1.12    # Balanceador
ping -c 4 192.168.1.13    # Backend 1
ping -c 4 192.168.1.14    # Backend 2/3
ping -c 4 192.168.1.15    # Cliente (si aplica)
```

**Si algún ping falla:** revisar cable Ethernet, puerto del switch, IP estática configurada, máscara de subred, y firewall del SO.

---

## 1. Arranque de procesos

Cada integrante ejecuta en **su laptop** el servicio que le corresponde:

```bash
# Integrante 3 (PC-3):
python3 backend/backend_server.py 9001

# Integrante 4 (PC-4, terminal 1):
python3 backend/backend_server.py 9002

# Integrante 4 o 5 (PC-4 o PC-5, terminal 2):
python3 backend/backend_server.py 9003

# Integrante 2 (PC-2):
python3 database/init_db.py
python3 balanceador/balanceador.py

# Integrante 1 (PC-1):
python3 orquestador/orquestador.py
```

---

## 2. Flujo completo (Orquestador → Balanceador → Backend por LAN)

```bash
curl http://192.168.1.11:8081/pagos
```

**Resultado esperado:** 200 OK con JSON indicando qué backend respondió (por ejemplo, puerto 9001).

---

## 3. Verificar Round Robin (rotación entre backends por LAN)

```bash
for i in 1 2 3 4 5 6; do curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool; done
```

**Resultado esperado:** La respuesta rota entre puertos 9001 → 9002 → 9003 → 9001 → 9002 → 9003, viajando por el switch a diferentes laptops.

---

## 4. Simular caída de un nodo (failover)

```bash
# En la PC-3 (Backend 1): Ctrl+C para detener el proceso
# Opcional: desconectar el cable Ethernet de la PC-3 del switch

# Esperar ≤5s para que el heartbeat lo detecte
# Desde otra laptop, probar:
curl http://192.168.1.11:8081/pagos
```

**Resultado esperado:** Sigue funcionando. Ya NO usa backend 9001. Solo rota entre 9002 y 9003.

---

## 5. Verificar SQLite en vivo

```bash
# En la PC-2 (Balanceador):
sqlite3 nodos.db "SELECT nombre, host, puerto, estado, ultima_revision FROM estado_nodos;"

# Ver log de cambios del Circuit Breaker:
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 10;"
```

---

## 6. Forzar apertura del Circuit Breaker

```bash
# Detener los 3 backends (Ctrl+C en cada laptop, o desconectar cables)
# Esperar ~5s para que el heartbeat los marque OFFLINE

# Desde el cliente (PC-5 u otra laptop):
for i in 1 2 3 4 5; do curl -s -w "\nHTTP %{http_code}\n" http://192.168.1.11:8081/pagos; sleep 1; done
```

**Resultado esperado:**
- Peticiones 1-3: Fallan (502/500), circuito CLOSED acumulando fallos
- Petición 4+: 503 inmediato (Circuit Breaker OPEN)

---

## 7. Verificar transición HALF_OPEN

```bash
# Con circuito OPEN, esperar 10 segundos:
sleep 10

# Hacer una petición:
curl -s -w "\nHTTP %{http_code}\n" http://192.168.1.11:8081/pagos
```

**Resultado con backends apagados:** 502/500 → vuelve a OPEN
**Resultado con backends levantados:** 200 OK → vuelve a CLOSED

---

## 8. Recuperación automática

```bash
# Levantar los 3 backends en sus respectivas laptops
# Si el circuito estaba en HALF_OPEN, la siguiente petición debe tener éxito:
curl -s -w "\nHTTP %{http_code}\n" http://192.168.1.11:8081/pagos

# Verificar en circuit_log que se registró la recuperación:
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
```

---

## 9. Verificar 503 rápido con circuito OPEN

```bash
# Con circuito ya abierto, medir tiempo de respuesta:
time curl -s -w "\nHTTP %{http_code}\n" http://192.168.1.11:8081/pagos
```

**Resultado esperado:** Respuesta en < 100ms con código 503 (sin esperar timeout de red).

---

## 10. Prueba de falla de capa física (desconexión de cable)

```bash
# 1. Asegurar que todo funciona correctamente
curl http://192.168.1.11:8081/pagos    # 200 OK

# 2. Desconectar FÍSICAMENTE el cable Ethernet de la PC-2 (Balanceador) del switch
#    (NO detener el proceso, solo desconectar el cable)

# 3. Esperar ~5s para que el heartbeat falle y el orquestador detecte el problema

# 4. Desde el cliente:
curl -s -w "\nHTTP %{http_code}\n" http://192.168.1.11:8081/pagos
#    Debe fallar (502/500) — el orquestador no puede alcanzar al balanceador

# 5. Repetir para forzar apertura del Circuit Breaker:
for i in 1 2 3 4 5; do curl -s -w " -> %{http_code}\n" http://192.168.1.11:8081/pagos; sleep 1; done

# 6. Reconectar el cable del switch
# 7. Esperar 10s y probar de nuevo (debe pasar HALF_OPEN → CLOSED)

# 8. Verificar en circuit_log que la caída física se manejó igual que una caída de software
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 10;"
```

**Observación clave:** Para el sistema, es **indistinguible** una caída de software (proceso detenido) de una caída física (cable desconectado). Ambas se detectan como "el nodo no responde" y generan la misma secuencia de estados en el Circuit Breaker.

---

## Checklist de verificación

- [ ] Todas las laptops tienen ping entre sí (capa 3 verificada)
- [ ] Los 3 backends responden `/health` con 200 OK (verificable desde otra laptop)
- [ ] El balanceador rota entre backends ONLINE (Round Robin) via LAN
- [ ] Al detener un backend, el heartbeat lo marca OFFLINE en ≤3s
- [ ] El tráfico se redistribuye a los backends restantes sin caída del servicio
- [ ] Al reactivar un backend, se integra automáticamente al pool
- [ ] El Circuit Breaker pasa CLOSED → OPEN tras 3 fallos consecutivos
- [ ] En estado OPEN, el cliente recibe 503 inmediato (< 100ms)
- [ ] Tras 10s en OPEN, pasa a HALF_OPEN y permite una prueba
- [ ] Si la prueba HALF_OPEN tiene éxito → CLOSED; si falla → OPEN
- [ ] Cada cambio de estado queda registrado en `circuit_log`
- [ ] La desconexión física de un cable se maneja igual que una caída de proceso
- [ ] No se usa ninguna librería externa (solo stdlib de Python)
- [ ] Todas las IPs provienen de `config/red.py` (nada hardcodeado)
- [ ] Todos los servidores bindean en `0.0.0.0` (alcanzables por LAN)

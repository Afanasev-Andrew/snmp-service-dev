## SNMP gRPC Service (prototype)

Spring Boot + gRPC сервис, вдохновлённый реализацией SNMP в OpenNMS (`core/snmp/api`, `impl-snmp4j`, `proxy-rpc-impl`), вынесенный в отдельный проект.

### Что есть сейчас
- gRPC контракт: `src/main/proto/snmp_service.proto` (Get / Set / Walk).
- Реализация SNMP через SNMP4J: `SnmpServiceImpl` (v1/v2c, v3 с auth/priv в простом виде).
- gRPC адаптер: `SnmpGrpcController` (стрим Walk).
- REST-шлюз для быстрой проверки: `SnmpRestController` (возвращает только первый батч для Walk).
- Трап-приёмник (черновик, логирует): `SnmpTrapReceiver`.
- Настройки портов: REST `8080`, gRPC `50051`.

### Как запустить
```bash
mvn spring-boot:run
```
или
```bash
mvn clean package
java -jar target/bulat-0.0.1-SNAPSHOT.jar
```

### Примеры вызовов
- gRPC: используйте сгенерированный клиент по `snmp_service.proto`.
- REST (для ручной проверки):
  - `POST /api/snmp/get`
  - `POST /api/snmp/set`
  - `POST /api/snmp/walk` (возвращает первый пакет; полный поток доступен в gRPC).

### Следующие шаги по реализации SNMP
1) **Углубить интеграцию SNMP4J**: вынести билд Target/USM/таймаутов в отдельный слой, добавить кеш пользователей, доработать v3 (AES256, SHA2, engineId/boots/time).  
2) **Типы VarBind**: сделать строгую типизацию (int/uint/counter/gauge/octet/opaque/ipaddress/objectId) и валидацию, добавить bi-directional mapping без потери типов.  
3) **Walk-стриминг**: настроить размер bulk, лимиты и обработку ошибок/обрыва; возможно, стримить пачками вместо “по событию”.  
4) **Trap/Inform**: либо gRPC-стрим для подписки, либо отправка в message-bus; добавить фильтрацию/безопасность.  
5) **Интеграционные тесты**: поднять mock SNMP агент (например, из OpenNMS `tests/mock-snmp-agent`) и прогнать end-to-end (Get/Set/Walk, ошибки, v3).

### Открытые вопросы
- Какие версии SNMP обязательны в первом релизе (v1/v2c/v3 + режимы v3)?
- Где храним креды/профили (Vault/DB/конфиг) и передаём ли в запросах ID профиля?
- Нужна ли полноценная приёмка Trap/Inform в этом сервисе или достаточно логирования?
- Требования к таймаутам/ретраям и ожидаемая нагрузка (rps, число устройств)?
- Требуются ли метрики/трейсинг (OpenTelemetry) и стандарт логов?



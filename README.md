# SNMP Monitoring Service

Простой SNMP-сервис для мониторинга сетевых устройств, созданный для иллюстрации понимания протокола SNMP.

## Описание

Сервис опрашивает SNMP-устройства в сети, получает данные с их датчиков (по OID из MIB) и отправляет их во внешние системы. Опросы выполняются автоматически каждые 5 минут через планировщик, также доступен ручной запуск через gRPC API.

## Архитектура

```
src/main/java/com/bulat/bulat/
├── Application.java                    # Главный класс Spring Boot
├── config/
│   └── SnmpConfig.java                # Конфигурация (включает планировщик)
├── controller/
│   ├── GrpcMonitoringController.java  # gRPC контроллер для управления мониторингом
│   └── SnmpOperationsController.java  # gRPC контроллер для базовых SNMP операций
├── service/
│   ├── SnmpPollingService.java        # Сервис опроса SNMP-устройств (Get, GetNext, GetBulk, Set, Walk)
│   ├── SnmpTrapReceiverService.java   # Сервис приема SNMP Trap/Inform
│   ├── DeviceDiscoveryService.java    # Управление устройствами (добавление/удаление)
│   ├── AlertService.java              # Отправка данных с датчиков и обработка Trap
│   └── PollingScheduler.java          # Планировщик автоматических опросов
└── model/
    ├── Device.java                     # Модель SNMP-устройства
    ├── SensorData.java                 # Данные с датчика устройства
    └── SnmpResponse.java               # Ответ от SNMP-устройства
```

## Основные концепции SNMP

### SNMP (Simple Network Management Protocol)
Протокол для управления и мониторинга сетевых устройств. Позволяет:
- **Читать** данные с устройств:
  - **Get** - чтение одного или нескольких OID
  - **GetNext** - чтение следующего OID (для обхода таблиц)
  - **GetBulk** - эффективное чтение больших таблиц (v2c/v3)
  - **Walk** - обход поддерева OID (последовательность GetNext)
- **Записывать** данные на устройства:
  - **Set** - запись значения в OID (требует write-доступ)
- **Получать** уведомления от устройств:
  - **Trap** - асинхронные уведомления о событиях (v1/v2c/v3)
  - **Inform** - Trap с подтверждением получения (v2c/v3)

### OID (Object Identifier)
Уникальный идентификатор объекта в MIB дереве. Примеры:
- `1.3.6.1.2.1.1.1.0` - системное описание устройства (sysDescr)
- `1.3.6.1.2.1.1.3.0` - время работы системы (sysUpTime)
- `1.3.6.1.2.1.2.2.1.10` - скорость входящего трафика на интерфейсе

### MIB (Management Information Base)
База данных, описывающая все доступные параметры устройства в виде дерева OID.

### SNMP версии
- **v1/v2c**: используют community string (пароль) для доступа
- **v3**: поддерживает аутентификацию и шифрование (authNoPriv, authPriv)

## Как запустить

### Требования
- Java 17+
- Maven 3.6+

### Запуск
```bash
mvn spring-boot:run
```

или

```bash
mvn clean package
java -jar target/bulat-0.0.1-SNAPSHOT.jar
```

Сервис запустится на:
- **gRPC порт**: 50051
- **REST порт**: 8080 (если нужен для отладки)

## Использование gRPC API

### Мониторинг устройств (MonitoringService)

#### Добавление устройства
```protobuf
rpc AddDevice(AddDeviceRequest) returns (AddDeviceResponse)
```

#### Ручной опрос устройства
```protobuf
rpc PollDevice(PollDeviceRequest) returns (PollDeviceResponse)
```

#### Управление планировщиком
```protobuf
rpc ControlPolling(ControlPollingRequest) returns (ControlPollingResponse)
```

### Базовые SNMP операции (SnmpService)

#### Get - чтение OID
```protobuf
rpc Get(SnmpGetRequest) returns (SnmpResponse)
```

#### GetNext - чтение следующего OID
```protobuf
rpc GetNext(SnmpGetNextRequest) returns (SnmpResponse)
```

#### GetBulk - эффективное чтение таблиц (v2c/v3)
```protobuf
rpc GetBulk(SnmpGetBulkRequest) returns (SnmpResponse)
```

#### Set - запись значения
```protobuf
rpc Set(SnmpSetRequest) returns (SnmpResponse)
```

#### Walk - обход поддерева (стриминг)
```protobuf
rpc Walk(SnmpWalkRequest) returns (stream SnmpResponse)
```

Полный список методов см. в `src/main/proto/snmp_service.proto`.

## SNMP Trap прием

Сервис автоматически слушает SNMP Trap на порту **162** (стандартный порт для Trap).

При получении Trap:
- Логируется информация о Trap (адрес отправителя, OID события, VarBind)
- Обрабатываются популярные Trap (coldStart, linkDown, linkUp, authenticationFailure)
- Для Inform автоматически отправляется подтверждение

Trap обрабатываются через `SnmpTrapReceiverService` и передаются в `AlertService` для дальнейшей обработки.

## Конфигурация

Настройки в `application.yaml`:
- `snmp.polling.enabled` - включить/выключить автоматический опрос
- `snmp.polling.interval-seconds` - интервал опроса (по умолчанию 300 сек = 5 минут)
- `snmp.polling.default-timeout-ms` - таймаут SNMP запроса
- `snmp.polling.default-retries` - количество повторов при ошибке

## Как это работает

1. **Добавление устройства**: через gRPC API добавляем устройство с его настройками SNMP
2. **Автоматический опрос**: планировщик каждые 5 минут опрашивает все активные устройства
3. **Получение данных**: для каждого OID выполняется SNMP Get запрос
4. **Отправка данных**: полученные данные отправляются через AlertService (в прототипе - логирование)

## Примеры популярных OID

- **Системная информация**:
  - `1.3.6.1.2.1.1.1.0` - описание системы
  - `1.3.6.1.2.1.1.3.0` - время работы
  - `1.3.6.1.2.1.1.5.0` - имя хоста

- **Интерфейсы**:
  - `1.3.6.1.2.1.2.2.1.2` - описание интерфейса
  - `1.3.6.1.2.1.2.2.1.10` - входящий трафик
  - `1.3.6.1.2.1.2.2.1.16` - исходящий трафик

## Комментарии в коде

Все значимые места в коде содержат подробные комментарии, объясняющие:
- Что делает метод
- Как работает SNMP протокол
- Что такое OID, MIB, VarBind, PDU
- Как работает опрос устройств

## Реализованные SNMP операции

✅ **Get** - чтение одного или нескольких OID  
✅ **GetNext** - чтение следующего OID в MIB дереве  
✅ **GetBulk** - эффективное чтение больших таблиц (v2c/v3)  
✅ **Set** - запись значений в OID на устройстве  
✅ **Walk** - обход поддерева OID с стримингом результатов  
✅ **Trap прием** - автоматический прием Trap v1/v2c/v3 на порту 162  
✅ **Inform обработка** - прием Inform с автоматическим подтверждением  

## Следующие шаги развития

1. **Хранение данных**: интеграция с БД (InfluxDB, TimescaleDB) для временных рядов
2. **Система мониторинга**: отправка в Prometheus/Grafana
3. **Очередь сообщений**: интеграция с Kafka/RabbitMQ
4. **Алерты**: проверка порогов и отправка уведомлений
5. **Автоматическое обнаружение**: сканирование сети для поиска устройств
6. **Отправка Trap**: возможность отправлять Trap от имени менеджера

## Вдохновлено

Архитектура и реализация вдохновлены проектом [OpenNMS](https://github.com/OpenNMS/opennms), но упрощена для прототипа и лучшего понимания SNMP протокола.

package com.bulat.bulat.service;

import com.bulat.bulat.model.Device;
import com.bulat.bulat.model.SensorData;
import com.bulat.bulat.model.SnmpResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.*;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.security.*;
import org.snmp4j.smi.*;
import org.snmp4j.transport.DefaultUdpTransportMapping;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Сервис для выполнения всех SNMP операций.
 * 
 * SNMP (Simple Network Management Protocol) поддерживает несколько типов операций:
 * 
 * 1. GET - чтение одного или нескольких OID. Устройство возвращает текущие значения.
 * 2. GETNEXT - чтение следующего OID в MIB дереве. Используется для обхода таблиц.
 * 3. GETBULK - эффективное чтение больших таблиц (только v2c/v3). За один запрос
 *    можно получить много строк таблицы.
 * 4. SET - запись значения в OID на устройстве. Требует write-доступ.
 * 5. WALK - обход поддерева OID (последовательность GETNEXT). Используется для
 *    чтения всей таблицы или группы связанных OID.
 * 
 * Процесс работы:
 * 1. Создаем SNMP сессию (UDP транспорт)
 * 2. Формируем PDU (Protocol Data Unit) с нужной операцией
 * 3. Создаем Target (настройки подключения: адрес, версия, credentials)
 * 4. Отправляем запрос и получаем ответ
 * 5. Обрабатываем VarBind (пары OID-значение) из ответа
 */
@Service
public class SnmpPollingService {
    
    private static final Logger LOG = LoggerFactory.getLogger(SnmpPollingService.class);
    
    /**
     * Опрашивает устройство и получает данные со всех указанных датчиков (OID).
     * 
     * @param device устройство для опроса
     * @return список данных с датчиков (SensorData)
     */
    public List<SensorData> pollDevice(Device device) {
        LOG.info("Polling device: {} ({})", device.getName(), device.getHost());
        
        if (device.getOidsToPoll().isEmpty()) {
            LOG.warn("Device {} has no OIDs to poll", device.getId());
            return new ArrayList<>();
        }
        
        Snmp snmp = null;
        try {
            // Создаем SNMP сессию для связи с устройством
            // UDP транспорт - стандартный для SNMP (порт 161)
            TransportMapping<?> transport = new DefaultUdpTransportMapping();
            snmp = new Snmp(transport);
            snmp.listen();
            
            // Формируем SNMP Get запрос
            // PDU (Protocol Data Unit) - это пакет данных SNMP протокола
            PDU pdu = new PDU();
            pdu.setType(PDU.GET);  // Тип операции: GET (чтение)
            
            // Добавляем все OID, которые нужно прочитать
            for (String oidStr : device.getOidsToPoll()) {
                pdu.add(new VariableBinding(new OID(oidStr)));
            }
            
            // Создаем Target (цель) - настройки подключения к устройству
            Target<?> target = createTarget(device);
            
            // Отправляем запрос и ждем ответ
            // send() - синхронная операция, блокируется до получения ответа или таймаута
            ResponseEvent<?> response = snmp.send(pdu, target);
            
            if (response == null || response.getResponse() == null) {
                LOG.error("No response from device {} (timeout)", device.getHost());
                device.setStatus(Device.DeviceStatus.UNREACHABLE);
                return new ArrayList<>();
            }
            
            PDU responsePdu = response.getResponse();
            
            // Проверяем ошибки SNMP
            if (responsePdu.getErrorStatus() != PDU.noError) {
                LOG.error("SNMP error from device {}: {}", device.getHost(), responsePdu.getErrorStatusText());
                device.setStatus(Device.DeviceStatus.ERROR);
                return new ArrayList<>();
            }
            
            // Успешный ответ - преобразуем VarBind в SensorData
            device.setStatus(Device.DeviceStatus.ACTIVE);
            device.setLastPollTime(System.currentTimeMillis());
            
            List<SensorData> sensorDataList = new ArrayList<>();
            for (VariableBinding vb : responsePdu.getVariableBindings()) {
                SensorData data = new SensorData();
                data.setDeviceId(device.getId());
                data.setOid(vb.getOid().toString());
                data.setValue(vb.getVariable().toString());
                data.setDataType(vb.getVariable().getSyntaxString());
                sensorDataList.add(data);
                
                LOG.debug("OID {} = {} ({})", data.getOid(), data.getValue(), data.getDataType());
            }
            
            LOG.info("Successfully polled {} sensors from device {}", sensorDataList.size(), device.getName());
            return sensorDataList;
            
        } catch (IOException e) {
            LOG.error("Error polling device {}: {}", device.getHost(), e.getMessage(), e);
            device.setStatus(Device.DeviceStatus.UNREACHABLE);
            return new ArrayList<>();
        } finally {
            if (snmp != null) {
                try {
                    snmp.close();
                } catch (IOException e) {
                    LOG.warn("Error closing SNMP session", e);
                }
            }
        }
    }
    
    /**
     * Создает Target (цель подключения) для SNMP запроса.
     * Target содержит адрес устройства, версию SNMP, credentials и таймауты.
     */
    private Target<?> createTarget(Device device) {
        // Формируем адрес устройства: "udp:IP:PORT"
        Address address = GenericAddress.parse("udp:" + device.getHost() + "/" + device.getPort());
        
        // Настройки таймаутов и повторов
        int retries = 2;      // Количество повторов при ошибке
        long timeout = 3000;   // Таймаут в миллисекундах
        
        String version = device.getSnmpVersion();
        
        if ("v1".equals(version)) {
            // SNMP v1 использует Community Target
            CommunityTarget<?> target = new CommunityTarget<>();
            target.setCommunity(new OctetString(device.getCommunity()));
            target.setAddress(address);
            target.setRetries(retries);
            target.setTimeout(timeout);
            target.setVersion(SnmpConstants.version1);
            return target;
            
        } else if ("v2c".equals(version) || version == null) {
            // SNMP v2c (самый популярный) - тоже Community Target
            CommunityTarget<?> target = new CommunityTarget<>();
            target.setCommunity(new OctetString(device.getCommunity()));
            target.setAddress(address);
            target.setRetries(retries);
            target.setTimeout(timeout);
            target.setVersion(SnmpConstants.version2c);
            return target;
            
        } else if ("v3".equals(version)) {
            // SNMP v3 использует User Target с аутентификацией и шифрованием
            UserTarget<?> target = new UserTarget<>();
            target.setAddress(address);
            target.setRetries(retries);
            target.setTimeout(timeout);
            target.setVersion(SnmpConstants.version3);
            target.setSecurityModel(SecurityModel.SECURITY_MODEL_USM);
            
            // Настраиваем пользователя USM (User-based Security Model)
            UsmUser user = createUsmUser(device);
            USM usm = (USM) SecurityModels.getInstance().getSecurityModel(new Integer32(SecurityModel.SECURITY_MODEL_USM));
            if (usm != null) {
                usm.addUser(user.getSecurityName(), user);
            }
            
            target.setSecurityName(user.getSecurityName());
            target.setSecurityLevel(determineSecurityLevel(device));
            
            return target;
        }
        
        throw new IllegalArgumentException("Unsupported SNMP version: " + version);
    }
    
    /**
     * Создает USM пользователя для SNMP v3.
     * USM (User-based Security Model) - модель безопасности для v3.
     */
    private UsmUser createUsmUser(Device device) {
        OID authProtocol = null;
        OID privProtocol = null;
        
        // Определяем протокол аутентификации
        if (device.getAuthProtocol() != null) {
            String auth = device.getAuthProtocol().toLowerCase();
            if (auth.contains("sha")) {
                authProtocol = AuthSHA.ID;
            } else {
                authProtocol = AuthMD5.ID;  // По умолчанию MD5
            }
        }
        
        // Определяем протокол шифрования
        if (device.getPrivProtocol() != null) {
            String priv = device.getPrivProtocol().toLowerCase();
            if (priv.contains("aes")) {
                privProtocol = PrivAES128.ID;
            } else {
                privProtocol = PrivDES.ID;  // По умолчанию DES
            }
        }
        
        return new UsmUser(
                new OctetString(device.getSecurityName()),
                authProtocol,
                device.getAuthPassword() != null ? new OctetString(device.getAuthPassword()) : null,
                privProtocol,
                device.getPrivPassword() != null ? new OctetString(device.getPrivPassword()) : null
        );
    }
    
    /**
     * Определяет уровень безопасности для SNMP v3.
     * Уровни: noAuthNoPriv, authNoPriv, authPriv
     */
    private int determineSecurityLevel(Device device) {
        boolean hasAuth = device.getAuthProtocol() != null && device.getAuthPassword() != null;
        boolean hasPriv = device.getPrivProtocol() != null && device.getPrivPassword() != null;
        
        if (hasAuth && hasPriv) {
            return SecurityLevel.AUTH_PRIV;      // Аутентификация + шифрование
        } else if (hasAuth) {
            return SecurityLevel.AUTH_NOPRIV;    // Только аутентификация
        } else {
            return SecurityLevel.NOAUTH_NOPRIV;  // Без безопасности
        }
    }
    
    // ==================== Дополнительные SNMP операции ====================
    
    /**
     * SNMP GETNEXT операция - чтение следующего OID в MIB дереве.
     * 
     * GETNEXT используется для обхода таблиц SNMP. Если вы знаете начало таблицы,
     * но не знаете все индексы строк, GETNEXT поможет получить следующую строку.
     * 
     * Пример: если таблица интерфейсов начинается с 1.3.6.1.2.1.2.2.1.1,
     * GETNEXT вернет первую строку таблицы (например, 1.3.6.1.2.1.2.2.1.1.1).
     * Повторные GETNEXT будут возвращать следующие строки.
     * 
     * @param device устройство для запроса
     * @param oid OID для GETNEXT (будет возвращен следующий OID в дереве)
     * @return ответ SNMP с VarBind (OID может отличаться от запрошенного!)
     */
    public SnmpResponse getNext(Device device, String oid) {
        LOG.info("SNMP GETNEXT: device={}, oid={}", device.getHost(), oid);
        
        Snmp snmp = null;
        try {
            TransportMapping<?> transport = new DefaultUdpTransportMapping();
            snmp = new Snmp(transport);
            snmp.listen();
            
            // GETNEXT PDU - запрашивает следующий OID после указанного
            PDU pdu = new PDU();
            pdu.setType(PDU.GETNEXT);  // Тип операции: GETNEXT
            pdu.add(new VariableBinding(new OID(oid)));
            
            Target<?> target = createTarget(device);
            ResponseEvent<?> response = snmp.send(pdu, target);
            
            return processResponse(response, "GETNEXT");
            
        } catch (IOException e) {
            LOG.error("Error in GETNEXT: {}", e.getMessage(), e);
            return createErrorResponse(SnmpResponse.ErrorCode.UNREACHABLE, e.getMessage());
        } finally {
            closeSnmp(snmp);
        }
    }
    
    /**
     * SNMP GETBULK операция - эффективное чтение больших таблиц (только v2c/v3).
     * 
     * GETBULK - это улучшенная версия GETNEXT для v2c/v3. За один запрос можно
     * получить много строк таблицы, что значительно быстрее чем множественные GETNEXT.
     * 
     * Параметры:
     * - nonRepeaters: количество OID, для которых нужен только один ответ (как GET)
     * - maxRepetitions: максимальное количество строк таблицы для каждого OID
     * 
     * Пример: если у вас таблица интерфейсов с 100 строками, один GETBULK
     * с maxRepetitions=100 может вернуть все строки за один запрос!
     * 
     * @param device устройство для запроса
     * @param oids список OID для GETBULK (обычно корни таблиц)
     * @param maxRepetitions максимальное количество строк для каждого OID
     * @return ответ SNMP с множеством VarBind
     */
    public SnmpResponse getBulk(Device device, List<String> oids, int maxRepetitions) {
        LOG.info("SNMP GETBULK: device={}, oids={}, maxRepetitions={}", 
                device.getHost(), oids, maxRepetitions);
        
        // GETBULK работает только с v2c и v3
        String version = device.getSnmpVersion();
        if ("v1".equals(version)) {
            LOG.warn("GETBULK not supported in SNMP v1, use GETNEXT instead");
            return createErrorResponse(SnmpResponse.ErrorCode.SNMP, 
                    "GETBULK requires SNMP v2c or v3");
        }
        
        Snmp snmp = null;
        try {
            TransportMapping<?> transport = new DefaultUdpTransportMapping();
            snmp = new Snmp(transport);
            snmp.listen();
            
            // GETBULK PDU - эффективное чтение таблиц
            PDU pdu = new PDU();
            pdu.setType(PDU.GETBULK);
            pdu.setMaxRepetitions(maxRepetitions);  // Максимум строк для каждого OID
            pdu.setNonRepeaters(0);  // Все OID обрабатываются как повторяющиеся
            
            for (String oidStr : oids) {
                pdu.add(new VariableBinding(new OID(oidStr)));
            }
            
            Target<?> target = createTarget(device);
            ResponseEvent<?> response = snmp.send(pdu, target);
            
            return processResponse(response, "GETBULK");
            
        } catch (IOException e) {
            LOG.error("Error in GETBULK: {}", e.getMessage(), e);
            return createErrorResponse(SnmpResponse.ErrorCode.UNREACHABLE, e.getMessage());
        } finally {
            closeSnmp(snmp);
        }
    }
    
    /**
     * SNMP SET операция - запись значения в OID на устройстве.
     * 
     * SET позволяет изменять конфигурацию устройства через SNMP.
     * ВАЖНО: не все OID доступны для записи (read-write), многие только read-only.
     * 
     * Примеры использования SET:
     * - Изменение имени устройства (sysName)
     * - Включение/выключение интерфейсов
     * - Изменение параметров конфигурации
     * 
     * Требования:
     * - Устройство должно поддерживать SET (не все устройства это делают)
     * - Community string должен иметь write-доступ (для v1/v2c)
     * - Для v3 нужны соответствующие права доступа
     * 
     * @param device устройство для записи
     * @param oid OID для записи
     * @param value значение для записи (как строка, будет преобразовано в нужный тип)
     * @param syntax тип данных SNMP (Integer32, OctetString, Counter32 и т.д.)
     * @return ответ SNMP с подтверждением записи
     */
    public SnmpResponse set(Device device, String oid, String value, String syntax) {
        LOG.info("SNMP SET: device={}, oid={}, value={}, syntax={}", 
                device.getHost(), oid, value, syntax);
        
        Snmp snmp = null;
        try {
            TransportMapping<?> transport = new DefaultUdpTransportMapping();
            snmp = new Snmp(transport);
            snmp.listen();
            
            // SET PDU - запись значения
            PDU pdu = new PDU();
            pdu.setType(PDU.SET);
            
            // Создаем VariableBinding с OID и значением
            // SNMP4J автоматически определит тип по syntax, но можно указать явно
            VariableBinding vb = new VariableBinding(new OID(oid));
            vb.setVariable(createVariable(value, syntax));
            pdu.add(vb);
            
            Target<?> target = createTarget(device);
            ResponseEvent<?> response = snmp.send(pdu, target);
            
            return processResponse(response, "SET");
            
        } catch (IOException e) {
            LOG.error("Error in SET: {}", e.getMessage(), e);
            return createErrorResponse(SnmpResponse.ErrorCode.UNREACHABLE, e.getMessage());
        } finally {
            closeSnmp(snmp);
        }
    }
    
    /**
     * SNMP WALK операция - обход поддерева OID.
     * 
     * WALK - это последовательность GETNEXT запросов, которая обходит все OID
     * в поддереве, начиная с указанного корня. Это самый удобный способ
     * прочитать всю таблицу SNMP.
     * 
     * Как работает WALK:
     * 1. Отправляем GETNEXT для корневого OID
     * 2. Получаем следующий OID и его значение
     * 3. Если полученный OID все еще в поддереве - повторяем GETNEXT
     * 4. Останавливаемся, когда выходим за пределы поддерева
     * 
     * Пример: WALK для 1.3.6.1.2.1.2.2.1 (таблица интерфейсов) вернет все
     * строки таблицы: 1.3.6.1.2.1.2.2.1.1.1, 1.3.6.1.2.1.2.2.1.1.2, и т.д.
     * 
     * @param device устройство для обхода
     * @param rootOid корневой OID поддерева для обхода
     * @return список всех VarBind в поддереве
     */
    public List<SnmpResponse> walk(Device device, String rootOid) {
        LOG.info("SNMP WALK: device={}, rootOid={}", device.getHost(), rootOid);
        
        Snmp snmp = null;
        try {
            TransportMapping<?> transport = new DefaultUdpTransportMapping();
            snmp = new Snmp(transport);
            snmp.listen();
            
            Target<?> target = createTarget(device);
            
            // Используем TreeUtils для удобного обхода поддерева
            // TreeUtils автоматически выполняет GETNEXT в цикле
            org.snmp4j.util.TreeUtils treeUtils = new org.snmp4j.util.TreeUtils(
                    snmp, 
                    new org.snmp4j.util.DefaultPDUFactory(PDU.GETBULK)  // Используем GETBULK для эффективности
            );
            
            OID root = new OID(rootOid);
            List<org.snmp4j.util.TreeEvent> events = treeUtils.getSubtree(target, root);
            
            if (events == null || events.isEmpty()) {
                LOG.warn("WALK returned no events for {}", rootOid);
                return List.of(createErrorResponse(SnmpResponse.ErrorCode.SNMP, 
                        "WALK returned no results"));
            }
            
            // Преобразуем TreeEvent в SnmpResponse
            List<SnmpResponse> responses = new ArrayList<>();
            for (org.snmp4j.util.TreeEvent event : events) {
                if (event.isError()) {
                    responses.add(createErrorResponse(SnmpResponse.ErrorCode.SNMP, 
                            event.getErrorMessage()));
                    continue;
                }
                
                if (event.getVariableBindings() == null) {
                    continue;
                }
                
                // Создаем успешный ответ с VarBind из события
                SnmpResponse snmpResponse = new SnmpResponse();
                snmpResponse.setErrorCode(SnmpResponse.ErrorCode.NONE);
                
                for (VariableBinding vb : event.getVariableBindings()) {
                    SnmpResponse.VarBind varBind = new SnmpResponse.VarBind(
                            vb.getOid().toString(),
                            vb.getVariable().toString(),
                            vb.getVariable().getSyntaxString()
                    );
                    snmpResponse.getVarBinds().add(varBind);
                }
                
                responses.add(snmpResponse);
            }
            
            LOG.info("WALK completed: {} events processed", responses.size());
            return responses;
            
        } catch (IOException e) {
            LOG.error("Error in WALK: {}", e.getMessage(), e);
            return List.of(createErrorResponse(SnmpResponse.ErrorCode.UNREACHABLE, 
                    e.getMessage()));
        } finally {
            closeSnmp(snmp);
        }
    }
    
    // ==================== Вспомогательные методы ====================
    
    /**
     * Обрабатывает SNMP ответ и преобразует в SnmpResponse.
     */
    private SnmpResponse processResponse(ResponseEvent<?> response, String operation) {
        if (response == null || response.getResponse() == null) {
            return createErrorResponse(SnmpResponse.ErrorCode.TIMEOUT, 
                    operation + " timeout or no response");
        }
        
        PDU responsePdu = response.getResponse();
        
        if (responsePdu.getErrorStatus() != PDU.noError) {
            return createErrorResponse(SnmpResponse.ErrorCode.SNMP, 
                    operation + " error: " + responsePdu.getErrorStatusText());
        }
        
        // Успешный ответ - преобразуем VarBind
        SnmpResponse snmpResponse = new SnmpResponse();
        snmpResponse.setErrorCode(SnmpResponse.ErrorCode.NONE);
        
        for (VariableBinding vb : responsePdu.getVariableBindings()) {
            SnmpResponse.VarBind varBind = new SnmpResponse.VarBind(
                    vb.getOid().toString(),
                    vb.getVariable().toString(),
                    vb.getVariable().getSyntaxString()
            );
            snmpResponse.getVarBinds().add(varBind);
        }
        
        return snmpResponse;
    }
    
    /**
     * Создает Variable (значение SNMP) из строки и типа.
     */
    private Variable createVariable(String value, String syntax) {
        // Упрощенная реализация - определяем тип по syntax
        // В production можно использовать более сложную логику
        if (syntax == null || syntax.isEmpty()) {
            return new OctetString(value);  // По умолчанию строка
        }
        
        String lowerSyntax = syntax.toLowerCase();
        
        if (lowerSyntax.contains("integer") || lowerSyntax.contains("int")) {
            try {
                return new Integer32(Integer.parseInt(value));
            } catch (NumberFormatException e) {
                return new OctetString(value);
            }
        } else if (lowerSyntax.contains("counter") || lowerSyntax.contains("gauge")) {
            try {
                return new Counter64(Long.parseLong(value));
            } catch (NumberFormatException e) {
                return new OctetString(value);
            }
        } else if (lowerSyntax.contains("oid")) {
            return new OID(value);
        } else {
            return new OctetString(value);  // По умолчанию строка
        }
    }
    
    /**
     * Создает ответ с ошибкой.
     */
    private SnmpResponse createErrorResponse(SnmpResponse.ErrorCode code, String message) {
        return new SnmpResponse(code, message);
    }
    
    /**
     * Закрывает SNMP сессию безопасно.
     */
    private void closeSnmp(Snmp snmp) {
        if (snmp != null) {
            try {
                snmp.close();
            } catch (IOException e) {
                LOG.warn("Error closing SNMP session", e);
            }
        }
    }
}


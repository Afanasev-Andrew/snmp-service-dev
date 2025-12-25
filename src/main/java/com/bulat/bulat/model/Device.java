package com.bulat.bulat.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Модель SNMP-устройства в сети.
 * 
 * SNMP устройство - это любое сетевое оборудование (роутер, коммутатор, сервер, IoT-датчик),
 * которое поддерживает протокол SNMP и может отвечать на SNMP-запросы.
 * 
 * Устройство идентифицируется по IP-адресу и имеет конфигурацию для подключения:
 * - версия SNMP (v1, v2c, v3)
 * - community string (для v1/v2c) или security credentials (для v3)
 * - список OID, которые нужно опрашивать (датчики)
 */
public class Device {
    private String id;              // Уникальный идентификатор устройства
    private String name;            // Человекочитаемое имя
    private String host;            // IP-адрес или hostname устройства
    private int port = 161;         // SNMP порт (по умолчанию 161)
    
    // SNMP версия: "v1", "v2c", "v3"
    private String snmpVersion = "v2c";
    
    // Для SNMP v1/v2c
    private String community = "public";  // Community string - пароль для доступа к устройству
    
    // Для SNMP v3
    private String securityName;     // Username для v3
    private String authProtocol;     // "MD5" или "SHA"
    private String authPassword;     // Пароль для аутентификации
    private String privProtocol;     // "DES" или "AES"
    private String privPassword;     // Пароль для шифрования
    
    // Список OID, которые нужно опрашивать на этом устройстве
    // OID (Object Identifier) - это уникальный идентификатор объекта в MIB дереве
    // Например: "1.3.6.1.2.1.1.1.0" - системное описание устройства
    private List<String> oidsToPoll = new ArrayList<>();
    
    // Статус устройства (активно, недоступно, ошибка)
    private DeviceStatus status = DeviceStatus.UNKNOWN;
    
    // Последнее время успешного опроса
    private Long lastPollTime;
    
    public Device() {
    }
    
    public Device(String id, String name, String host) {
        this.id = id;
        this.name = name;
        this.host = host;
    }
    
    // Getters and Setters
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public String getHost() {
        return host;
    }
    
    public void setHost(String host) {
        this.host = host;
    }
    
    public int getPort() {
        return port;
    }
    
    public void setPort(int port) {
        this.port = port;
    }
    
    public String getSnmpVersion() {
        return snmpVersion;
    }
    
    public void setSnmpVersion(String snmpVersion) {
        this.snmpVersion = snmpVersion;
    }
    
    public String getCommunity() {
        return community;
    }
    
    public void setCommunity(String community) {
        this.community = community;
    }
    
    public String getSecurityName() {
        return securityName;
    }
    
    public void setSecurityName(String securityName) {
        this.securityName = securityName;
    }
    
    public String getAuthProtocol() {
        return authProtocol;
    }
    
    public void setAuthProtocol(String authProtocol) {
        this.authProtocol = authProtocol;
    }
    
    public String getAuthPassword() {
        return authPassword;
    }
    
    public void setAuthPassword(String authPassword) {
        this.authPassword = authPassword;
    }
    
    public String getPrivProtocol() {
        return privProtocol;
    }
    
    public void setPrivProtocol(String privProtocol) {
        this.privProtocol = privProtocol;
    }
    
    public String getPrivPassword() {
        return privPassword;
    }
    
    public void setPrivPassword(String privPassword) {
        this.privPassword = privPassword;
    }
    
    public List<String> getOidsToPoll() {
        return oidsToPoll;
    }
    
    public void setOidsToPoll(List<String> oidsToPoll) {
        this.oidsToPoll = oidsToPoll;
    }
    
    public DeviceStatus getStatus() {
        return status;
    }
    
    public void setStatus(DeviceStatus status) {
        this.status = status;
    }
    
    public Long getLastPollTime() {
        return lastPollTime;
    }
    
    public void setLastPollTime(Long lastPollTime) {
        this.lastPollTime = lastPollTime;
    }
    
    public enum DeviceStatus {
        UNKNOWN,      // Статус не определен
        ACTIVE,       // Устройство активно и отвечает на запросы
        UNREACHABLE,  // Устройство недоступно (таймаут, сеть)
        ERROR         // Ошибка при опросе (неверные креды, SNMP ошибка)
    }
}






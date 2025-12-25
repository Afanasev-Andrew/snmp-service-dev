package com.bulat.bulat.model;

import java.time.Instant;

/**
 * Данные с датчика устройства, полученные через SNMP.
 * 
 * Датчик (sensor) - это конкретный параметр устройства, который можно прочитать через SNMP.
 * Например: температура процессора, использование памяти, скорость интерфейса и т.д.
 * 
 * Каждый датчик идентифицируется OID (Object Identifier) из MIB дерева.
 * MIB (Management Information Base) - это база данных, описывающая все доступные
 * параметры устройства в виде дерева OID.
 * 
 * Примеры популярных OID:
 * - 1.3.6.1.2.1.1.1.0 - системное описание (sysDescr)
 * - 1.3.6.1.2.1.1.3.0 - время работы системы (sysUpTime)
 * - 1.3.6.1.2.1.2.2.1.10 - скорость входящего трафика на интерфейсе
 */
public class SensorData {
    private String deviceId;        // ID устройства, с которого получены данные
    private String oid;             // OID датчика (например, "1.3.6.1.2.1.1.1.0")
    private String value;           // Значение датчика (может быть число, строка, hex)
    private String dataType;        // Тип данных SNMP (Counter32, Gauge32, OctetString, Integer и т.д.)
    private Instant timestamp;     // Время получения данных
    private String description;     // Человекочитаемое описание (если известно из MIB)
    
    public SensorData() {
        this.timestamp = Instant.now();
    }
    
    public SensorData(String deviceId, String oid, String value, String dataType) {
        this.deviceId = deviceId;
        this.oid = oid;
        this.value = value;
        this.dataType = dataType;
        this.timestamp = Instant.now();
    }
    
    // Getters and Setters
    public String getDeviceId() {
        return deviceId;
    }
    
    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }
    
    public String getOid() {
        return oid;
    }
    
    public void setOid(String oid) {
        this.oid = oid;
    }
    
    public String getValue() {
        return value;
    }
    
    public void setValue(String value) {
        this.value = value;
    }
    
    public String getDataType() {
        return dataType;
    }
    
    public void setDataType(String dataType) {
        this.dataType = dataType;
    }
    
    public Instant getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    @Override
    public String toString() {
        return String.format("SensorData{deviceId='%s', oid='%s', value='%s', type='%s', time=%s}",
                deviceId, oid, value, dataType, timestamp);
    }
}






package com.bulat.bulat.service;

import com.bulat.bulat.model.Device;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Сервис для управления устройствами (discovery и хранение).
 * 
 * Device Discovery - это процесс обнаружения устройств в сети.
 * В простом случае устройства добавляются вручную через gRPC API.
 * В более сложных сценариях можно реализовать автоматическое обнаружение
 * через сканирование сети (ping + SNMP опрос).
 * 
 * Здесь мы храним список устройств в памяти (для прототипа).
 * В production это должно быть в базе данных.
 */
@Service
public class DeviceDiscoveryService {
    
    private static final Logger LOG = LoggerFactory.getLogger(DeviceDiscoveryService.class);
    
    // Хранилище устройств в памяти (для прототипа)
    // В production: использовать базу данных (PostgreSQL, MongoDB и т.д.)
    private final Map<String, Device> devices = new ConcurrentHashMap<>();
    
    private final SnmpPollingService snmpPollingService;
    
    public DeviceDiscoveryService(SnmpPollingService snmpPollingService) {
        this.snmpPollingService = snmpPollingService;
    }
    
    /**
     * Добавляет новое устройство для мониторинга.
     * 
     * @param device устройство для добавления
     * @return добавленное устройство
     */
    public Device addDevice(Device device) {
        LOG.info("Adding device: {} ({})", device.getName(), device.getHost());
        devices.put(device.getId(), device);
        return device;
    }
    
    /**
     * Получает устройство по ID.
     */
    public Device getDevice(String deviceId) {
        return devices.get(deviceId);
    }
    
    /**
     * Получает все устройства.
     */
    public List<Device> getAllDevices() {
        return new ArrayList<>(devices.values());
    }
    
    /**
     * Получает список активных устройств (которые нужно опрашивать).
     */
    public List<Device> getActiveDevices() {
        return devices.values().stream()
                .filter(d -> d.getStatus() != Device.DeviceStatus.UNREACHABLE)
                .toList();
    }
    
    /**
     * Удаляет устройство.
     */
    public boolean removeDevice(String deviceId) {
        Device removed = devices.remove(deviceId);
        if (removed != null) {
            LOG.info("Removed device: {}", deviceId);
            return true;
        }
        return false;
    }
    
    /**
     * Обновляет устройство.
     */
    public Device updateDevice(Device device) {
        if (devices.containsKey(device.getId())) {
            LOG.info("Updating device: {}", device.getId());
            devices.put(device.getId(), device);
            return device;
        }
        throw new IllegalArgumentException("Device not found: " + device.getId());
    }
    
    /**
     * Простая проверка доступности устройства через SNMP.
     * Выполняет SNMP Get запрос на системный OID (sysDescr).
     * 
     * @param device устройство для проверки
     * @return true если устройство отвечает на SNMP запросы
     */
    public boolean discoverDevice(Device device) {
        LOG.info("Discovering device: {}", device.getHost());
        
        // Временно добавляем системный OID для проверки
        List<String> originalOids = new ArrayList<>(device.getOidsToPoll());
        device.getOidsToPoll().clear();
        device.getOidsToPoll().add("1.3.6.1.2.1.1.1.0");  // sysDescr - системное описание
        
        try {
            var result = snmpPollingService.pollDevice(device);
            
            // Восстанавливаем оригинальные OID
            device.getOidsToPoll().clear();
            device.getOidsToPoll().addAll(originalOids);
            
            boolean reachable = !result.isEmpty();
            LOG.info("Device {} is {}", device.getHost(), reachable ? "reachable" : "unreachable");
            return reachable;
            
        } catch (Exception e) {
            LOG.error("Error discovering device {}: {}", device.getHost(), e.getMessage());
            device.getOidsToPoll().clear();
            device.getOidsToPoll().addAll(originalOids);
            return false;
        }
    }
}


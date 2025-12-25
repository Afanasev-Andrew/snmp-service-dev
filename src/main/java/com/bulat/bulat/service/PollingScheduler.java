package com.bulat.bulat.service;

import com.bulat.bulat.model.Device;
import com.bulat.bulat.model.SensorData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Планировщик периодических опросов устройств.
 * 
 * Планировщик использует Spring @Scheduled для автоматического запуска
 * опросов всех устройств с заданным интервалом (по умолчанию 5 минут).
 * 
 * Процесс работы:
 * 1. Планировщик запускается каждые 5 минут
 * 2. Получает список всех активных устройств
 * 3. Для каждого устройства вызывает SnmpPollingService
 * 4. Полученные данные отправляет через AlertService
 * 
 * Cron выражение: 0 */5 * * * ? означает "каждые 5 минут"
 * Можно настроить через application.yaml: polling.interval.seconds
 ***/

@Service
public class PollingScheduler {
    
    private static final Logger LOG = LoggerFactory.getLogger(PollingScheduler.class);
    
    private final DeviceDiscoveryService deviceDiscoveryService;
    private final SnmpPollingService snmpPollingService;
    private final AlertService alertService;
    
    // Флаг для включения/выключения автоматических опросов
    private boolean pollingEnabled = true;
    
    public PollingScheduler(DeviceDiscoveryService deviceDiscoveryService,
                           SnmpPollingService snmpPollingService,
                           AlertService alertService) {
        this.deviceDiscoveryService = deviceDiscoveryService;
        this.snmpPollingService = snmpPollingService;
        this.alertService = alertService;
    }
    
    /**
     * Автоматический опрос всех устройств каждые 5 минут.
     * 
     * @Scheduled - аннотация Spring для периодического выполнения метода.
     * fixedRate = 300000 означает выполнение каждые 300000 миллисекунд (5 минут).
     */
    @Scheduled(fixedRate = 300000) // 5 минут = 300000 мс
    public void pollAllDevices() {
        if (!pollingEnabled) {
            LOG.debug("Polling is disabled, skipping scheduled poll");
            return;
        }
        
        LOG.info("Starting scheduled polling of all devices");
        
        List<Device> devices = deviceDiscoveryService.getActiveDevices();
        
        if (devices.isEmpty()) {
            LOG.info("No active devices to poll");
            return;
        }
        
        LOG.info("Polling {} devices", devices.size());
        
        for (Device device : devices) {
            try {
                // Опрашиваем устройство
                List<SensorData> sensorData = snmpPollingService.pollDevice(device);
                
                // Отправляем данные во внешнюю систему
                if (!sensorData.isEmpty()) {
                    alertService.sendSensorData(sensorData);
                }
                
            } catch (Exception e) {
                LOG.error("Error polling device {}: {}", device.getId(), e.getMessage(), e);
            }
        }
        
        LOG.info("Scheduled polling completed");
    }
    
    /**
     * Ручной запуск опроса всех устройств (можно вызвать через gRPC).
     */
    public void pollAllDevicesNow() {
        LOG.info("Manual polling triggered");
        pollAllDevices();
    }
    
    /**
     * Ручной запуск опроса конкретного устройства.
     */
    public List<SensorData> pollDeviceNow(String deviceId) {
        Device device = deviceDiscoveryService.getDevice(deviceId);
        if (device == null) {
            throw new IllegalArgumentException("Device not found: " + deviceId);
        }
        
        LOG.info("Manual polling of device: {}", deviceId);
        List<SensorData> sensorData = snmpPollingService.pollDevice(device);
        
        if (!sensorData.isEmpty()) {
            alertService.sendSensorData(sensorData);
        }
        
        return sensorData;
    }
    
    public boolean isPollingEnabled() {
        return pollingEnabled;
    }
    
    public void setPollingEnabled(boolean pollingEnabled) {
        this.pollingEnabled = pollingEnabled;
        LOG.info("Polling enabled: {}", pollingEnabled);
    }
}






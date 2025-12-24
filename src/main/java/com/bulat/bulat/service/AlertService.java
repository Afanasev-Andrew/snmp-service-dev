package com.bulat.bulat.service;

import com.bulat.bulat.model.SensorData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.List;

/**
 * Сервис для отправки данных с датчиков во внешние системы.
 * 
 * Alert Service - это сервис, который получает данные с датчиков после опроса
 * и отправляет их куда-то (в базу данных, в систему мониторинга, в очередь сообщений и т.д.).
 * 
 * В прототипе мы просто логируем данные.
 * В production здесь может быть:
 * - Запись в базу данных (InfluxDB, TimescaleDB для временных рядов)
 * - Отправка в систему мониторинга (Prometheus, Grafana)
 * - Отправка в очередь сообщений (Kafka, RabbitMQ)
 * - Отправка уведомлений при превышении порогов (email, Slack, PagerDuty)
 */
@Service
public class AlertService {
    
    private static final Logger LOG = LoggerFactory.getLogger(AlertService.class);
    
    private final SnmpTrapReceiverService trapReceiverService;
    
    public AlertService(SnmpTrapReceiverService trapReceiverService) {
        this.trapReceiverService = trapReceiverService;
    }
    
    /**
     * Регистрируем себя как слушателя Trap при старте.
     */
    @PostConstruct
    public void init() {
        trapReceiverService.addListener(this::handleTrap);
        LOG.info("AlertService registered as Trap listener");
    }
    
    /**
     * Отправляет данные с датчиков во внешнюю систему.
     * 
     * @param sensorDataList список данных с датчиков
     */
    public void sendSensorData(List<SensorData> sensorDataList) {
        if (sensorDataList.isEmpty()) {
            return;
        }
        
        LOG.info("Sending {} sensor data points", sensorDataList.size());
        
        // В прототипе просто логируем данные
        // В production здесь будет реальная отправка
        for (SensorData data : sensorDataList) {
            LOG.info("Sensor data: {}", data);
            
            // TODO: Реализовать отправку в базу данных
            // Пример: saveToDatabase(data);
            
            // TODO: Реализовать отправку в систему мониторинга
            // Пример: sendToPrometheus(data);
            
            // TODO: Реализовать проверку порогов и отправку алертов
            // Пример: checkThresholdsAndAlert(data);
        }
        
        LOG.debug("Sensor data sent successfully");
    }
    
    /**
     * Проверяет пороги значений датчиков и отправляет алерты при превышении.
     * 
     * @param sensorData данные датчика для проверки
     */
    public void checkThresholdsAndAlert(SensorData sensorData) {
        // TODO: Реализовать проверку порогов
        // Пример логики:
        // - Если значение температуры > 80°C -> отправить критический алерт
        // - Если использование памяти > 90% -> отправить предупреждение
        // - Если интерфейс down -> отправить алерт
        
        LOG.debug("Checking thresholds for sensor: {}", sensorData.getOid());
    }
    
    /**
     * Обрабатывает полученный SNMP Trap.
     * 
     * Trap - это асинхронное уведомление от устройства о каком-то событии.
     * Например: перезагрузка устройства, падение интерфейса, превышение порога и т.д.
     * 
     * @param trapData данные Trap (адрес отправителя, OID события, VarBind)
     */
    private void handleTrap(SnmpTrapReceiverService.TrapData trapData) {
        LOG.info("Received SNMP Trap: {}", trapData);
        
        // В прототипе просто логируем Trap
        // В production здесь может быть:
        // - Сохранение в БД для истории событий
        // - Отправка в систему мониторинга (Prometheus, Grafana)
        // - Отправка в очередь сообщений (Kafka, RabbitMQ)
        // - Генерация алертов (email, Slack, PagerDuty)
        // - Обновление статуса устройства в системе
        
        // Пример обработки популярных Trap OID:
        String trapOid = trapData.getTrapOid();
        
        // coldStart - устройство перезагрузилось
        if (trapOid.contains("1.3.6.1.6.3.1.1.5.1") || trapOid.contains("coldStart")) {
            LOG.warn("Device {}:{} reported coldStart (reboot)", 
                    trapData.getSourceAddress(), trapData.getSourcePort());
            // TODO: Обновить статус устройства, отправить алерт
        }
        
        // linkDown - интерфейс упал
        else if (trapOid.contains("1.3.6.1.6.3.1.1.5.3") || trapOid.contains("linkDown")) {
            LOG.error("Device {}:{} reported linkDown (interface failure)", 
                    trapData.getSourceAddress(), trapData.getSourcePort());
            // TODO: Отправить критический алерт, обновить статус интерфейса
        }
        
        // linkUp - интерфейс поднялся
        else if (trapOid.contains("1.3.6.1.6.3.1.1.5.4") || trapOid.contains("linkUp")) {
            LOG.info("Device {}:{} reported linkUp (interface recovered)", 
                    trapData.getSourceAddress(), trapData.getSourcePort());
            // TODO: Обновить статус интерфейса, закрыть связанные алерты
        }
        
        // authenticationFailure - ошибка аутентификации
        else if (trapOid.contains("1.3.6.1.6.3.1.1.5.5") || trapOid.contains("authenticationFailure")) {
            LOG.warn("Device {}:{} reported authenticationFailure", 
                    trapData.getSourceAddress(), trapData.getSourcePort());
            // TODO: Отправить предупреждение о проблемах с доступом
        }
        
        // Другие Trap - логируем как есть
        else {
            LOG.info("Device {}:{} sent trap with OID: {}", 
                    trapData.getSourceAddress(), trapData.getSourcePort(), trapOid);
        }
        
        // Логируем все VarBind из Trap для отладки
        for (SnmpTrapReceiverService.VarBindData vb : trapData.getVarBinds()) {
            LOG.debug("Trap VarBind: {}", vb);
        }
    }
}


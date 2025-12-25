package com.bulat.bulat.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Конфигурация SNMP сервиса.
 * 
 * @EnableScheduling - включает поддержку планировщика задач Spring (@Scheduled).
 * Это необходимо для автоматического опроса устройств по расписанию.
 */
@Configuration
@EnableScheduling
public class SnmpConfig {
    // Конфигурация SNMP будет здесь, если понадобится
    // Например, настройки пула соединений, таймауты по умолчанию и т.д.
}






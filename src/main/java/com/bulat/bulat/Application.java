package com.bulat.bulat;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Главный класс Spring Boot приложения для SNMP мониторинга.
 * 
 * Этот сервис предоставляет:
 * - gRPC API для управления устройствами и опросами
 * - Автоматический планировщик опросов (каждые 5 минут)
 * - Отправку данных с датчиков во внешние системы
 * 
 * Архитектура:
 * - model/ - модели данных (Device, SensorData, SnmpResponse)
 * - service/ - бизнес-логика (опрос, discovery, алерты)
 * - controller/ - gRPC контроллеры для API
 * - config/ - конфигурация Spring (планировщик, бины)
 */
@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}






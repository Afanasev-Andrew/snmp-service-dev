package com.bulat.bulat.controller;

import com.bulat.bulat.model.Device;
import com.bulat.bulat.model.SensorData;
import com.bulat.bulat.service.AlertService;
import com.bulat.bulat.service.DeviceDiscoveryService;
import com.bulat.bulat.service.PollingScheduler;
import com.bulat.snmp.v1.SnmpServiceProto.*;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.stream.Collectors;

/**
 * gRPC контроллер для управления мониторингом SNMP-устройств.
 * 
 * Этот контроллер предоставляет высокоуровневый API для:
 * - Добавления/удаления устройств для мониторинга
 * - Ручного запуска опросов устройств
 * - Управления автоматическим планировщиком опросов
 * 
 * gRPC (gRPC Remote Procedure Calls) - это современный фреймворк для RPC,
 * использующий Protocol Buffers для сериализации и HTTP/2 для транспорта.
 * 
 * Преимущества gRPC:
 * - Типобезопасность (через proto файлы)
 * - Высокая производительность (бинарный протокол)
 * - Поддержка стриминга (для больших объемов данных)
 * - Кроссплатформенность (Java, Go, Python, C++ и т.д.)
 */
@GrpcService
public class GrpcMonitoringController extends MonitoringServiceGrpc.MonitoringServiceImplBase {
    
    private static final Logger LOG = LoggerFactory.getLogger(GrpcMonitoringController.class);
    
    private final DeviceDiscoveryService deviceDiscoveryService;
    private final PollingScheduler pollingScheduler;
    private final AlertService alertService;
    
    public GrpcMonitoringController(DeviceDiscoveryService deviceDiscoveryService,
                                     PollingScheduler pollingScheduler,
                                     AlertService alertService) {
        this.deviceDiscoveryService = deviceDiscoveryService;
        this.pollingScheduler = pollingScheduler;
        this.alertService = alertService;
    }
    
    /**
     * Добавляет новое устройство для мониторинга.
     * 
     * Устройство должно содержать:
     * - IP адрес (host)
     * - SNMP версию и credentials (community для v1/v2c или security для v3)
     * - Список OID для опроса
     */
    @Override
    public void addDevice(AddDeviceRequest request, StreamObserver<AddDeviceResponse> responseObserver) {
        LOG.info("gRPC: Adding device: {}", request.getDevice().getName());
        
        try {
            Device device = convertProtoToDevice(request.getDevice());
            Device added = deviceDiscoveryService.addDevice(device);
            
            AddDeviceResponse response = AddDeviceResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Device added successfully")
                    .setDevice(convertDeviceToProto(added))
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error adding device", e);
            AddDeviceResponse response = AddDeviceResponse.newBuilder()
                    .setSuccess(false)
                    .setMessage("Error: " + e.getMessage())
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * Получает информацию об устройстве по ID.
     */
    @Override
    public void getDevice(GetDeviceRequest request, StreamObserver<GetDeviceResponse> responseObserver) {
        LOG.info("gRPC: Getting device: {}", request.getDeviceId());
        
        Device device = deviceDiscoveryService.getDevice(request.getDeviceId());
        
        if (device == null) {
            GetDeviceResponse response = GetDeviceResponse.newBuilder().build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            return;
        }
        
        GetDeviceResponse response = GetDeviceResponse.newBuilder()
                .setDevice(convertDeviceToProto(device))
                .build();
        
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
    
    /**
     * Получает список всех устройств.
     */
    @Override
    public void listDevices(ListDevicesRequest request, StreamObserver<ListDevicesResponse> responseObserver) {
        LOG.info("gRPC: Listing all devices");
        
        List<Device> devices = deviceDiscoveryService.getAllDevices();
        
        ListDevicesResponse response = ListDevicesResponse.newBuilder()
                .addAllDevices(devices.stream()
                        .map(this::convertDeviceToProto)
                        .collect(Collectors.toList()))
                .build();
        
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
    
    /**
     * Удаляет устройство из мониторинга.
     */
    @Override
    public void removeDevice(GetDeviceRequest request, StreamObserver<AddDeviceResponse> responseObserver) {
        LOG.info("gRPC: Removing device: {}", request.getDeviceId());
        
        boolean removed = deviceDiscoveryService.removeDevice(request.getDeviceId());
        
        AddDeviceResponse response = AddDeviceResponse.newBuilder()
                .setSuccess(removed)
                .setMessage(removed ? "Device removed successfully" : "Device not found")
                .build();
        
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
    
    /**
     * Выполняет ручной опрос конкретного устройства.
     * 
     * Опрос выполняется немедленно, не дожидаясь следующего запланированного цикла.
     */
    @Override
    public void pollDevice(PollDeviceRequest request, StreamObserver<PollDeviceResponse> responseObserver) {
        LOG.info("gRPC: Polling device: {}", request.getDeviceId());
        
        try {
            List<SensorData> sensorData = pollingScheduler.pollDeviceNow(request.getDeviceId());
            
            PollDeviceResponse response = PollDeviceResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Device polled successfully")
                    .addAllSensorData(sensorData.stream()
                            .map(this::convertSensorDataToProto)
                            .collect(Collectors.toList()))
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error polling device", e);
            PollDeviceResponse response = PollDeviceResponse.newBuilder()
                    .setSuccess(false)
                    .setMessage("Error: " + e.getMessage())
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * Выполняет ручной опрос всех устройств.
     */
    @Override
    public void pollAllDevices(PollAllDevicesRequest request, StreamObserver<PollAllDevicesResponse> responseObserver) {
        LOG.info("gRPC: Polling all devices");
        
        try {
            pollingScheduler.pollAllDevicesNow();
            
            List<Device> devices = deviceDiscoveryService.getAllDevices();
            int totalSensors = devices.stream()
                    .mapToInt(d -> d.getOidsToPoll().size())
                    .sum();
            
            PollAllDevicesResponse response = PollAllDevicesResponse.newBuilder()
                    .setDevicesPolled(devices.size())
                    .setTotalSensors(totalSensors)
                    .setMessage("All devices polled successfully")
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error polling all devices", e);
            PollAllDevicesResponse response = PollAllDevicesResponse.newBuilder()
                    .setMessage("Error: " + e.getMessage())
                    .build();
            
            responseObserver.onNext(response);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * Включает/выключает автоматический планировщик опросов.
     */
    @Override
    public void controlPolling(ControlPollingRequest request, StreamObserver<ControlPollingResponse> responseObserver) {
        LOG.info("gRPC: Setting polling enabled: {}", request.getEnable());
        
        pollingScheduler.setPollingEnabled(request.getEnable());
        
        ControlPollingResponse response = ControlPollingResponse.newBuilder()
                .setPollingEnabled(pollingScheduler.isPollingEnabled())
                .setMessage("Polling " + (request.getEnable() ? "enabled" : "disabled"))
                .build();
        
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
    
    /**
     * Получает статус планировщика опросов.
     */
    @Override
    public void getPollingStatus(ListDevicesRequest request, StreamObserver<ControlPollingResponse> responseObserver) {
        ControlPollingResponse response = ControlPollingResponse.newBuilder()
                .setPollingEnabled(pollingScheduler.isPollingEnabled())
                .setMessage("Polling is " + (pollingScheduler.isPollingEnabled() ? "enabled" : "disabled"))
                .build();
        
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
    
    // Вспомогательные методы для конвертации между proto и domain моделями
    
    private Device convertProtoToDevice(com.bulat.snmp.v1.SnmpServiceProto.Device proto) {
        Device device = new Device();
        device.setId(proto.getId());
        device.setName(proto.getName());
        device.setHost(proto.getHost());
        device.setPort(proto.getPort() > 0 ? proto.getPort() : 161);
        device.setSnmpVersion(proto.getSnmpVersion());
        device.setCommunity(proto.getCommunity());
        device.setSecurityName(proto.getSecurityName());
        device.setAuthProtocol(proto.getAuthProtocol());
        device.setAuthPassword(proto.getAuthPassword());
        device.setPrivProtocol(proto.getPrivProtocol());
        device.setPrivPassword(proto.getPrivPassword());
        device.setOidsToPoll(proto.getOidsToPollList());
        return device;
    }
    
    private com.bulat.snmp.v1.SnmpServiceProto.Device convertDeviceToProto(Device device) {
        return com.bulat.snmp.v1.SnmpServiceProto.Device.newBuilder()
                .setId(device.getId())
                .setName(device.getName())
                .setHost(device.getHost())
                .setPort(device.getPort())
                .setSnmpVersion(device.getSnmpVersion() != null ? device.getSnmpVersion() : "v2c")
                .setCommunity(device.getCommunity() != null ? device.getCommunity() : "")
                .setSecurityName(device.getSecurityName() != null ? device.getSecurityName() : "")
                .setAuthProtocol(device.getAuthProtocol() != null ? device.getAuthProtocol() : "")
                .setAuthPassword(device.getAuthPassword() != null ? device.getAuthPassword() : "")
                .setPrivProtocol(device.getPrivProtocol() != null ? device.getPrivProtocol() : "")
                .setPrivPassword(device.getPrivPassword() != null ? device.getPrivPassword() : "")
                .addAllOidsToPoll(device.getOidsToPoll())
                .build();
    }
    
    private com.bulat.snmp.v1.SnmpServiceProto.SensorData convertSensorDataToProto(SensorData sensorData) {
        return com.bulat.snmp.v1.SnmpServiceProto.SensorData.newBuilder()
                .setDeviceId(sensorData.getDeviceId())
                .setOid(sensorData.getOid())
                .setValue(sensorData.getValue())
                .setDataType(sensorData.getDataType())
                .setTimestamp(sensorData.getTimestamp().toEpochMilli())
                .setDescription(sensorData.getDescription() != null ? sensorData.getDescription() : "")
                .build();
    }
}


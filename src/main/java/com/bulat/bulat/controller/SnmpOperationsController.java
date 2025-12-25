package com.bulat.bulat.controller;

import com.bulat.bulat.model.Device;
import com.bulat.bulat.model.SnmpResponse;
import com.bulat.bulat.service.SnmpPollingService;
import com.bulat.snmp.v1.SnmpServiceProto.*;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * gRPC контроллер для базовых SNMP операций.
 * 
 * Этот контроллер предоставляет низкоуровневый API для прямых SNMP операций:
 * - Get - чтение OID
 * - GetNext - чтение следующего OID
 * - GetBulk - эффективное чтение таблиц
 * - Set - запись значений
 * - Walk - обход поддерева
 * 
 * Эти операции можно использовать для:
 * - Ручного тестирования SNMP устройств
 * - Отладки проблем с устройствами
 * - Выполнения специфических запросов, не входящих в стандартный опрос
 */
@GrpcService
public class SnmpOperationsController extends SnmpServiceGrpc.SnmpServiceImplBase {
    
    private static final Logger LOG = LoggerFactory.getLogger(SnmpOperationsController.class);
    
    private final SnmpPollingService snmpPollingService;
    
    public SnmpOperationsController(SnmpPollingService snmpPollingService) {
        this.snmpPollingService = snmpPollingService;
    }
    
    /**
     * SNMP GET операция - чтение одного или нескольких OID.
     */
    @Override
    public void get(SnmpGetRequest request, StreamObserver<SnmpResponse> responseObserver) {
        LOG.info("gRPC GET: host={}, oids={}", 
                request.getAgent().getHost(), request.getOidsList().size());
        
        try {
            Device device = convertAgentToDevice(request.getAgent());
            List<String> oids = request.getOidsList().stream()
                    .map(Oid::getValue)
                    .toList();
            
            // Используем существующий метод pollDevice, но только для Get
            // В реальности можно создать отдельный метод get()
            SnmpResponse response = executeGet(device, oids);
            
            responseObserver.onNext(convertToProto(response));
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error in GET", e);
            SnmpResponse errorResponse = SnmpResponse.newBuilder()
                    .setError(ErrorCode.ERROR_UNKNOWN)
                    .setErrorMessage(e.getMessage())
                    .build();
            responseObserver.onNext(errorResponse);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * SNMP GETNEXT операция - чтение следующего OID в MIB дереве.
     */
    @Override
    public void getNext(SnmpGetNextRequest request, StreamObserver<SnmpResponse> responseObserver) {
        LOG.info("gRPC GETNEXT: host={}, oid={}", 
                request.getAgent().getHost(), request.getOid().getValue());
        
        try {
            Device device = convertAgentToDevice(request.getAgent());
            SnmpResponse response = snmpPollingService.getNext(device, request.getOid().getValue());
            
            responseObserver.onNext(convertToProto(response));
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error in GETNEXT", e);
            SnmpResponse errorResponse = SnmpResponse.newBuilder()
                    .setError(ErrorCode.ERROR_UNKNOWN)
                    .setErrorMessage(e.getMessage())
                    .build();
            responseObserver.onNext(errorResponse);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * SNMP GETBULK операция - эффективное чтение больших таблиц (v2c/v3).
     */
    @Override
    public void getBulk(SnmpGetBulkRequest request, StreamObserver<SnmpResponse> responseObserver) {
        LOG.info("gRPC GETBULK: host={}, oids={}, maxRepetitions={}", 
                request.getAgent().getHost(), request.getOidsList().size(), 
                request.getMaxRepetitions());
        
        try {
            Device device = convertAgentToDevice(request.getAgent());
            List<String> oids = request.getOidsList().stream()
                    .map(Oid::getValue)
                    .toList();
            
            int maxRepetitions = request.getMaxRepetitions() > 0 ? request.getMaxRepetitions() : 10;
            SnmpResponse response = snmpPollingService.getBulk(device, oids, maxRepetitions);
            
            responseObserver.onNext(convertToProto(response));
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error in GETBULK", e);
            SnmpResponse errorResponse = SnmpResponse.newBuilder()
                    .setError(ErrorCode.ERROR_UNKNOWN)
                    .setErrorMessage(e.getMessage())
                    .build();
            responseObserver.onNext(errorResponse);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * SNMP SET операция - запись значения в OID на устройстве.
     */
    @Override
    public void set(SnmpSetRequest request, StreamObserver<SnmpResponse> responseObserver) {
        LOG.info("gRPC SET: host={}, varbinds={}", 
                request.getAgent().getHost(), request.getVarbindsList().size());
        
        try {
            Device device = convertAgentToDevice(request.getAgent());
            
            // SET может содержать несколько VarBind, но для простоты обрабатываем первый
            if (request.getVarbindsList().isEmpty()) {
                throw new IllegalArgumentException("SET request must contain at least one VarBind");
            }
            
            VarBind firstVb = request.getVarbindsList().get(0);
            SnmpResponse response = snmpPollingService.set(
                    device,
                    firstVb.getOid().getValue(),
                    firstVb.getValue(),
                    firstVb.getSyntax()
            );
            
            responseObserver.onNext(convertToProto(response));
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error in SET", e);
            SnmpResponse errorResponse = SnmpResponse.newBuilder()
                    .setError(ErrorCode.ERROR_UNKNOWN)
                    .setErrorMessage(e.getMessage())
                    .build();
            responseObserver.onNext(errorResponse);
            responseObserver.onCompleted();
        }
    }
    
    /**
     * SNMP WALK операция - обход поддерева OID (стриминг результатов).
     */
    @Override
    public void walk(SnmpWalkRequest request, StreamObserver<SnmpResponse> responseObserver) {
        LOG.info("gRPC WALK: host={}, rootOid={}", 
                request.getAgent().getHost(), request.getRootOid().getValue());
        
        try {
            Device device = convertAgentToDevice(request.getAgent());
            List<SnmpResponse> responses = snmpPollingService.walk(
                    device, 
                    request.getRootOid().getValue()
            );
            
            // Стримим все ответы
            for (SnmpResponse response : responses) {
                responseObserver.onNext(convertToProto(response));
            }
            
            responseObserver.onCompleted();
            
        } catch (Exception e) {
            LOG.error("Error in WALK", e);
            SnmpResponse errorResponse = SnmpResponse.newBuilder()
                    .setError(ErrorCode.ERROR_UNKNOWN)
                    .setErrorMessage(e.getMessage())
                    .build();
            responseObserver.onNext(errorResponse);
            responseObserver.onCompleted();
        }
    }
    
    // ==================== Вспомогательные методы ====================
    
    /**
     * Выполняет SNMP GET (временная реализация, можно оптимизировать).
     */
    private SnmpResponse executeGet(Device device, List<String> oids) {
        // Временно используем pollDevice, но только для Get
        // В production можно создать отдельный метод get() в SnmpPollingService
        device.setOidsToPoll(oids);
        var sensorDataList = snmpPollingService.pollDevice(device);
        
        SnmpResponse response = new SnmpResponse();
        response.setErrorCode(SnmpResponse.ErrorCode.NONE);
        
        for (var sensorData : sensorDataList) {
            SnmpResponse.VarBind varBind = new SnmpResponse.VarBind(
                    sensorData.getOid(),
                    sensorData.getValue(),
                    sensorData.getDataType()
            );
            response.getVarBinds().add(varBind);
        }
        
        return response;
    }
    
    /**
     * Конвертирует SnmpAgent (proto) в Device (domain model).
     */
    private Device convertAgentToDevice(SnmpAgent agent) {
        Device device = new Device();
        device.setHost(agent.getHost());
        device.setPort(agent.getPort() > 0 ? agent.getPort() : 161);
        
        // Конвертируем версию SNMP
        switch (agent.getVersion()) {
            case SNMPv1:
                device.setSnmpVersion("v1");
                break;
            case SNMPv2c:
                device.setSnmpVersion("v2c");
                break;
            case SNMPv3:
                device.setSnmpVersion("v3");
                break;
            default:
                device.setSnmpVersion("v2c");  // По умолчанию
        }
        
        device.setCommunity(agent.getCommunity());
        device.setSecurityName(agent.getSecurityName());
        device.setAuthProtocol(agent.getAuthProtocol());
        device.setAuthPassword(agent.getAuthPassword());
        device.setPrivProtocol(agent.getPrivProtocol());
        device.setPrivPassword(agent.getPrivPassword());
        
        return device;
    }
    
    /**
     * Конвертирует SnmpResponse (domain) в SnmpResponse (proto).
     */
    private com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse convertToProto(SnmpResponse response) {
        com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse.Builder builder = 
                com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse.newBuilder();
        
        // Конвертируем ErrorCode
        ErrorCode errorCode;
        switch (response.getErrorCode()) {
            case NONE:
                errorCode = ErrorCode.ERROR_NONE;
                break;
            case TIMEOUT:
                errorCode = ErrorCode.ERROR_TIMEOUT;
                break;
            case UNREACHABLE:
                errorCode = ErrorCode.ERROR_UNREACHABLE;
                break;
            case AUTH:
                errorCode = ErrorCode.ERROR_AUTH;
                break;
            case SNMP:
                errorCode = ErrorCode.ERROR_SNMP;
                break;
            default:
                errorCode = ErrorCode.ERROR_UNKNOWN;
        }
        
        builder.setError(errorCode);
        if (response.getErrorMessage() != null) {
            builder.setErrorMessage(response.getErrorMessage());
        }
        
        // Конвертируем VarBind
        for (SnmpResponse.VarBind vb : response.getVarBinds()) {
            VarBind protoVb = VarBind.newBuilder()
                    .setOid(Oid.newBuilder().setValue(vb.getOid()).build())
                    .setValue(vb.getValue())
                    .setSyntax(vb.getSyntax())
                    .build();
            builder.addVarbinds(protoVb);
        }
        
        return builder.build();
    }
}






package com.bulat.bulat.snmp.grpc;

import com.bulat.bulat.snmp.core.SnmpService;
import com.bulat.snmp.v1.SnmpServiceGrpc;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpAgent;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpGetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpSetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpWalkRequest;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * gRPC адаптер. Делает минимальный маппинг proto -> внутренний сервис -> proto.
 */
@GrpcService
public class SnmpGrpcController extends SnmpServiceGrpc.SnmpServiceImplBase {

    private static final Logger LOG = LoggerFactory.getLogger(SnmpGrpcController.class);
    private final SnmpService snmpService;

    public SnmpGrpcController(SnmpService snmpService) {
        this.snmpService = snmpService;
    }

    @Override
    public void get(SnmpGetRequest request, StreamObserver<SnmpResponse> responseObserver) {
        SnmpAgent agent = request.getAgent();
        Mono<SnmpResponse> result = snmpService.get(agent, request);
        result.subscribe(
                response -> {
                    responseObserver.onNext(response);
                    responseObserver.onCompleted();
                },
                error -> {
                    LOG.error("SNMP GET failed", error);
                    responseObserver.onError(error);
                }
        );
    }

    @Override
    public void set(SnmpSetRequest request, StreamObserver<SnmpResponse> responseObserver) {
        SnmpAgent agent = request.getAgent();
        Mono<SnmpResponse> result = snmpService.set(agent, request);
        result.subscribe(
                response -> {
                    responseObserver.onNext(response);
                    responseObserver.onCompleted();
                },
                error -> {
                    LOG.error("SNMP SET failed", error);
                    responseObserver.onError(error);
                }
        );
    }

    @Override
    public void walk(SnmpWalkRequest request, StreamObserver<SnmpResponse> responseObserver) {
        SnmpAgent agent = request.getAgent();
        Flux<SnmpResponse> result = snmpService.walk(agent, request);
        result.subscribe(
                responseObserver::onNext,
                error -> {
                    LOG.error("SNMP WALK failed", error);
                    responseObserver.onError(error);
                },
                responseObserver::onCompleted
        );
    }
}


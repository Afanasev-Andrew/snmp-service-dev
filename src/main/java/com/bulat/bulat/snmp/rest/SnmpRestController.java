package com.bulat.bulat.snmp.rest;

import com.bulat.bulat.snmp.core.SnmpService;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpAgent;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpGetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpSetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpWalkRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Дополнительный REST-шлюз для проверки без gRPC-клиента.
 * В проде можно отключить, если не нужен.
 */
@RestController
@RequestMapping("/api/snmp")
public class SnmpRestController {

    private final SnmpService snmpService;

    public SnmpRestController(SnmpService snmpService) {
        this.snmpService = snmpService;
    }

    @PostMapping("/get")
    public Mono<ResponseEntity<SnmpResponse>> get(@RequestBody SnmpGetRequest request) {
        SnmpAgent agent = request.getAgent();
        return snmpService.get(agent, request).map(ResponseEntity::ok);
    }

    @PostMapping("/set")
    public Mono<ResponseEntity<SnmpResponse>> set(@RequestBody SnmpSetRequest request) {
        SnmpAgent agent = request.getAgent();
        return snmpService.set(agent, request).map(ResponseEntity::ok);
    }

    @PostMapping("/walk")
    public Mono<ResponseEntity<SnmpResponse>> walk(@RequestBody SnmpWalkRequest request) {
        SnmpAgent agent = request.getAgent();
        // Для REST вернём только первый батч; полноценно поток отдаётся через gRPC.
        return snmpService.walk(agent, request).next().map(ResponseEntity::ok);
    }
}


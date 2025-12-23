package com.bulat.bulat.snmp.core;

import com.bulat.snmp.v1.SnmpServiceProto.SnmpAgent;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpGetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpSetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpWalkRequest;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Тонкий интерфейс над SNMP-клиентом.
 */
public interface SnmpService {
    Mono<SnmpResponse> get(SnmpAgent agent, SnmpGetRequest request);
    Mono<SnmpResponse> set(SnmpAgent agent, SnmpSetRequest request);
    Flux<SnmpResponse> walk(SnmpAgent agent, SnmpWalkRequest request);
}


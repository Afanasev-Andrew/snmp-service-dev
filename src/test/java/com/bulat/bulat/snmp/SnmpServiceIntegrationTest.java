package com.bulat.bulat.snmp;

import com.bulat.bulat.snmp.core.SnmpService;
import com.bulat.snmp.v1.SnmpServiceProto;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Заглушка для интеграционных тестов с mock SNMP агентом.
 * TODO: поднять mock агента (например, из OpenNMS tests/mock-snmp-agent) и прогнать Get/Set/Walk.
 */
@SpringBootTest
class SnmpServiceIntegrationTest {

    @Autowired
    SnmpService snmpService;

    @Test
    @Disabled("TODO: подключить mock SNMP агент и проверить end-to-end")
    void shouldGetFromMockAgent() {
        SnmpServiceProto.SnmpAgent agent = SnmpServiceProto.SnmpAgent.newBuilder()
                .setHost("127.0.0.1")
                .setPort(16100) // TODO: порт мок-агента
                .setVersion(SnmpServiceProto.SnmpVersion.SNMPv2c)
                .setCommunity("public")
                .build();

        SnmpServiceProto.SnmpGetRequest req = SnmpServiceProto.SnmpGetRequest.newBuilder()
                .setAgent(agent)
                .addOids(SnmpServiceProto.Oid.newBuilder().setValue("1.3.6.1.2.1.1.1.0"))
                .build();

        snmpService.get(agent, req).block(); // assert позже, когда подключим mock агент
    }
}








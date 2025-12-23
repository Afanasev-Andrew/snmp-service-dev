package com.bulat.bulat.snmp.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.Snmp;
import org.snmp4j.TransportMapping;
import org.snmp4j.security.SecurityModels;
import org.snmp4j.security.SecurityProtocols;
import org.snmp4j.security.USM;
import org.snmp4j.smi.OctetString;
import org.snmp4j.transport.DefaultUdpTransportMapping;
import org.snmp4j.mp.MPv3;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class SnmpConfiguration {
    private static final Logger LOG = LoggerFactory.getLogger(SnmpConfiguration.class);

    @Bean(destroyMethod = "close")
    public Snmp snmp() throws IOException {
        TransportMapping<?> transport = new DefaultUdpTransportMapping();
        Snmp snmp = new Snmp(transport);

        // Базовая инициализация USM для SNMPv3. Пользователи добавляются динамически.
        USM usm = new USM(SecurityProtocols.getInstance(), new OctetString(MPv3.createLocalEngineID()), 0);
        SecurityModels.getInstance().addSecurityModel(usm);

        snmp.listen();
        LOG.info("SNMP transport started");
        return snmp;
    }
}


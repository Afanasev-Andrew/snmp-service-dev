package com.bulat.bulat.snmp.trap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.CommandResponder;
import org.snmp4j.CommandResponderEvent;
import org.snmp4j.Snmp;
import org.snmp4j.PDU;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.OID;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * Черновик трап-приёмника. Пока просто логирует входящие события.
 * TODO: прокинуть в gRPC-стрим или message-bus при необходимости.
 */
@Component
public class SnmpTrapReceiver implements CommandResponder {
    private static final Logger LOG = LoggerFactory.getLogger(SnmpTrapReceiver.class);
    private final Snmp snmp;

    public SnmpTrapReceiver(Snmp snmp) {
        this.snmp = snmp;
    }

    @PostConstruct
    public void init() {
        // Регистрация обработчика трапов
        snmp.addCommandResponder(this);
        LOG.info("SNMP Trap receiver registered (listening on same transport as SNMP client)");
    }

    @Override
    public void processPdu(CommandResponderEvent event) {
        if (event == null || event.getPDU() == null) {
            return;
        }
        String peer = event.getPeerAddress() != null ? event.getPeerAddress().toString() : "unknown";
        OID trapOid = event.getPDU().getType() == PDU.V1TRAP ? event.getPDU().getEnterprise() : event.getPDU().getVariableBindings()
                .stream()
                .filter(vb -> vb.getOid().startsWith(SnmpConstants.snmpTrapOID))
                .map(vb -> vb.getOid())
                .findFirst()
                .orElse(null);

        LOG.info("Received SNMP Trap from {} oid={} pduType={} varBinds={}",
                peer,
                trapOid,
                event.getPDU().getType(),
                event.getPDU().getVariableBindings());

        // TODO: здесь можно пробросить событие в gRPC стрим/шину сообщений.
    }
}


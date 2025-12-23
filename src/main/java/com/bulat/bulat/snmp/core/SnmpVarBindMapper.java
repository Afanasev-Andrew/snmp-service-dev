package com.bulat.bulat.snmp.core;

import com.bulat.snmp.v1.SnmpServiceProto.VarBind;
import org.snmp4j.smi.*;

/**
 * Преобразование VarBind <-> SNMP4J VariableBinding.
 * Поддерживаем базовые типы; остальное считаем OctetString с TODO для расширения.
 */
public final class SnmpVarBindMapper {
    private SnmpVarBindMapper() {}

    public static VariableBinding toVariableBinding(VarBind varBind) {
        OID oid = new OID(varBind.getOid().getValue());
        Variable variable = toVariable(varBind.getValue(), varBind.getSyntax());
        return new VariableBinding(oid, variable);
    }

    public static VarBind fromVariableBinding(VariableBinding vb) {
        String syntax = vb.getVariable().getSyntaxString();
        return VarBind.newBuilder()
                .setOid(com.bulat.snmp.v1.SnmpServiceProto.Oid.newBuilder().setValue(vb.getOid().toDottedString()))
                .setValue(vb.getVariable().toString())
                .setSyntax(syntax == null ? "" : syntax)
                .build();
    }

    private static Variable toVariable(String value, String syntax) {
        if (syntax == null) {
            syntax = "";
        }
        String normalized = syntax.trim().toLowerCase();
        try {
            switch (normalized) {
                case "counter64":
                    return new Counter64(Long.parseUnsignedLong(value));
                case "gauge32":
                case "gauge":
                    return new Gauge32(Long.parseLong(value));
                case "integer":
                case "integer32":
                    return new Integer32(Integer.parseInt(value));
                case "unsigned32":
                case "counter32":
                    return new UnsignedInteger32(Long.parseLong(value));
                case "timeticks":
                    return new TimeTicks(Long.parseLong(value));
                case "ipaddress":
                    return new IpAddress(value);
                case "opaque":
                    return new Opaque(value.getBytes());
                case "objectid":
                case "oid":
                    return new OID(value);
                case "octetstring":
                default:
                    // По умолчанию трактуем как строку.
                    return new OctetString(value);
            }
        } catch (Exception e) {
            // Если не смогли распарсить, отправим как OctetString с исходным значением.
            return new OctetString(value);
        }
    }
}


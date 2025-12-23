package com.bulat.bulat.snmp.core;

import com.bulat.snmp.v1.SnmpServiceProto.ErrorCode;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpAgent;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpGetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpResponse;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpSetRequest;
import com.bulat.snmp.v1.SnmpServiceProto.SnmpWalkRequest;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.*;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.MPv3;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.security.*;
import org.snmp4j.smi.*;
import org.snmp4j.util.DefaultPDUFactory;
import org.snmp4j.util.TreeEvent;
import org.snmp4j.util.TreeUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Реализация SNMP-операций через SNMP4J.
 * TODO: добавить кеш USM пользователей/профилей, аккуратное управление пулами.
 */
@Service
public class SnmpServiceImpl implements SnmpService {

    private static final Logger LOG = LoggerFactory.getLogger(SnmpServiceImpl.class);
    private final Snmp snmp;

    public SnmpServiceImpl(Snmp snmp) {
        this.snmp = snmp;
    }

    @Override
    public Mono<SnmpResponse> get(SnmpAgent agent, SnmpGetRequest request) {
        return Mono.fromCallable(() -> executeGet(agent, request))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<SnmpResponse> set(SnmpAgent agent, SnmpSetRequest request) {
        return Mono.fromCallable(() -> executeSet(agent, request))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<SnmpResponse> walk(SnmpAgent agent, SnmpWalkRequest request) {
        return Flux.defer(() -> Flux.fromIterable(executeWalk(agent, request)))
                .subscribeOn(Schedulers.boundedElastic());
    }

    private SnmpResponse executeGet(SnmpAgent agent, SnmpGetRequest request) throws IOException {
        Target<Address> target = buildTarget(agent);
        PDU pdu = new PDU();
        pdu.setType(PDU.GET);
        request.getOidsList().forEach(oid -> pdu.add(new VariableBinding(new OID(oid.getValue()))));

        ResponseEvent<Address> response = snmp.send(pdu, target);
        if (response == null || response.getResponse() == null) {
            return error(ErrorCode.ERROR_TIMEOUT, "timeout or no response");
        }

        PDU respPdu = response.getResponse();
        if (respPdu.getErrorStatus() != PDU.noError) {
            return error(ErrorCode.ERROR_SNMP, respPdu.getErrorStatusText());
        }

        List<com.bulat.snmp.v1.SnmpServiceProto.VarBind> varBinds = respPdu.getVariableBindings()
                .stream()
                .map(SnmpVarBindMapper::fromVariableBinding)
                .collect(Collectors.toList());

        return SnmpResponse.newBuilder()
                .setError(ErrorCode.ERROR_NONE)
                .addAllVarbinds(varBinds)
                .build();
    }

    private SnmpResponse executeSet(SnmpAgent agent, SnmpSetRequest request) throws IOException {
        Target<Address> target = buildTarget(agent);
        PDU pdu = new PDU();
        pdu.setType(PDU.SET);
        request.getVarbindsList().forEach(vb -> pdu.add(SnmpVarBindMapper.toVariableBinding(vb)));

        ResponseEvent<Address> response = snmp.send(pdu, target);
        if (response == null || response.getResponse() == null) {
            return error(ErrorCode.ERROR_TIMEOUT, "timeout or no response");
        }

        PDU respPdu = response.getResponse();
        if (respPdu.getErrorStatus() != PDU.noError) {
            return error(ErrorCode.ERROR_SNMP, respPdu.getErrorStatusText());
        }

        List<com.bulat.snmp.v1.SnmpServiceProto.VarBind> varBinds = respPdu.getVariableBindings()
                .stream()
                .map(SnmpVarBindMapper::fromVariableBinding)
                .collect(Collectors.toList());

        return SnmpResponse.newBuilder()
                .setError(ErrorCode.ERROR_NONE)
                .addAllVarbinds(varBinds)
                .build();
    }

    private List<SnmpResponse> executeWalk(SnmpAgent agent, SnmpWalkRequest request) {
        Target<Address> target = buildTarget(agent);
        TreeUtils treeUtils = new TreeUtils(snmp, new DefaultPDUFactory(PDU.GETBULK));
        List<TreeEvent> events = treeUtils.getSubtree(target, new OID(request.getRootOid().getValue()));
        if (events == null) {
            return List.of(error(ErrorCode.ERROR_TIMEOUT, "walk returned null events"));
        }

        return events.stream()
                .filter(Objects::nonNull)
                .map(event -> {
                    if (event.isError()) {
                        return error(ErrorCode.ERROR_SNMP, event.getErrorMessage());
                    }
                    if (event.getVariableBindings() == null) {
                        return error(ErrorCode.ERROR_SNMP, "empty variable bindings");
                    }
                    List<com.bulat.snmp.v1.SnmpServiceProto.VarBind> varBinds = Arrays.stream(event.getVariableBindings())
                            .map(SnmpVarBindMapper::fromVariableBinding)
                            .collect(Collectors.toList());
                    return SnmpResponse.newBuilder()
                            .setError(ErrorCode.ERROR_NONE)
                            .addAllVarbinds(varBinds)
                            .build();
                })
                .collect(Collectors.toList());
    }

    private Target<Address> buildTarget(SnmpAgent agent) {
        Address address = GenericAddress.parse("udp:" + agent.getHost() + "/" + (agent.getPort() == 0 ? 161 : agent.getPort()));
        int retries = agent.getRetries() > 0 ? agent.getRetries() : 1;
        long timeout = agent.getTimeoutMs() > 0 ? agent.getTimeoutMs() : 2000;

        switch (agent.getVersion()) {
            case SNMPv1:
                CommunityTarget<Address> v1Target = new CommunityTarget<>();
                v1Target.setCommunity(new OctetString(agent.getCommunity()));
                v1Target.setAddress(address);
                v1Target.setRetries(retries);
                v1Target.setTimeout(timeout);
                v1Target.setVersion(SnmpConstants.version1);
                return v1Target;
            case SNMPv2c:
            case SNMP_VERSION_UNSPECIFIED: // по умолчанию v2c
                CommunityTarget<Address> v2Target = new CommunityTarget<>();
                v2Target.setCommunity(new OctetString(agent.getCommunity()));
                v2Target.setAddress(address);
                v2Target.setRetries(retries);
                v2Target.setTimeout(timeout);
                v2Target.setVersion(SnmpConstants.version2c);
                return v2Target;
            case SNMPv3:
                return buildV3Target(agent, address, retries, timeout);
            default:
                throw new StatusRuntimeException(io.grpc.Status.INVALID_ARGUMENT.withDescription("Unsupported SNMP version"));
        }
    }

    private Target<Address> buildV3Target(SnmpAgent agent, Address address, int retries, long timeout) {
        // Определяем протоколы аутентификации/приватности. Если не заданы, идём в noAuthNoPriv.
        OID authProtocol = null;
        OID privProtocol = null;

        if (hasText(agent.getAuthProtocol())) {
            String proto = agent.getAuthProtocol().trim().toLowerCase();
            if (proto.contains("sha")) {
                authProtocol = AuthSHA.ID;
            } else {
                authProtocol = AuthMD5.ID;
            }
        }
        if (hasText(agent.getPrivProtocol())) {
            String proto = agent.getPrivProtocol().trim().toLowerCase();
            if (proto.contains("aes")) {
                privProtocol = PrivAES128.ID;
            } else {
                privProtocol = PrivDES.ID;
            }
        }

        // Добавляем/обновляем пользователя в USM.
        UsmUser user = new UsmUser(
                new OctetString(agent.getSecurityName()),
                authProtocol,
                hasText(agent.getAuthPassword()) ? new OctetString(agent.getAuthPassword()) : null,
                privProtocol,
                hasText(agent.getPrivPassword()) ? new OctetString(agent.getPrivPassword()) : null
        );
        USM usm = (USM) SecurityModels.getInstance().getSecurityModel(new Integer32(SecurityModel.SECURITY_MODEL_USM));
        if (usm != null) {
            usm.addUser(user.getSecurityName(), user);
        }

        UserTarget<Address> target = new UserTarget<>();
        target.setSecurityModel(SecurityModel.SECURITY_MODEL_USM);
        target.setSecurityLevel(resolveSecurityLevel(authProtocol, privProtocol));
        target.setSecurityName(new OctetString(agent.getSecurityName()));
        target.setRetries(retries);
        target.setTimeout(timeout);
        target.setVersion(SnmpConstants.version3);
        target.setAddress(address);
        if (hasText(agent.getContextName())) {
            target.setContextName(new OctetString(agent.getContextName()));
        }
        if (hasText(agent.getContextEngineId())) {
            target.setContextEngineID(new OctetString(agent.getContextEngineId()));
        }
        return target;
    }

    private int resolveSecurityLevel(OID authProtocol, OID privProtocol) {
        if (authProtocol == null && privProtocol == null) {
            return SecurityLevel.NOAUTH_NOPRIV;
        } else if (authProtocol != null && privProtocol == null) {
            return SecurityLevel.AUTH_NOPRIV;
        } else if (authProtocol != null) {
            return SecurityLevel.AUTH_PRIV;
        } else {
            // невалидная комбинация
            return SecurityLevel.NOAUTH_NOPRIV;
        }
    }

    private SnmpResponse error(ErrorCode code, String message) {
        return SnmpResponse.newBuilder()
                .setError(code)
                .setErrorMessage(message == null ? "" : message)
                .build();
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}


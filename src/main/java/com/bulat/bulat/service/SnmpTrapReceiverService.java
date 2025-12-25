package com.bulat.bulat.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.*;
import org.snmp4j.mp.MPv1;
import org.snmp4j.mp.MPv2c;
import org.snmp4j.mp.MPv3;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.security.SecurityModels;
import org.snmp4j.security.SecurityProtocols;
import org.snmp4j.security.USM;
import org.snmp4j.smi.*;
import org.snmp4j.transport.DefaultUdpTransportMapping;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Сервис для приема SNMP Trap и Inform сообщений.
 * 
 * SNMP Trap - это асинхронные уведомления, которые устройства отправляют
 * менеджеру при возникновении определенных событий (например, перезагрузка,
 * ошибка интерфейса, превышение порога и т.д.).
 * 
 * Типы Trap:
 * 1. SNMPv1 Trap - старый формат, используется редко
 * 2. SNMPv2c Trap - улучшенный формат с более структурированными данными
 * 3. SNMPv3 Trap - с поддержкой безопасности (аутентификация, шифрование)
 * 4. SNMP Inform - Trap с подтверждением получения (требует ответа)
 * 
 * Как работает прием Trap:
 * 1. Сервис открывает UDP порт 162 (стандартный для SNMP Trap)
 * 2. Регистрирует CommandResponder - обработчик входящих Trap
 * 3. При получении Trap извлекает информацию:
 *    - Адрес отправителя
 *    - OID события (что произошло)
 *    - VarBind с данными события
 * 4. Передает Trap слушателям (listeners) для обработки
 * 
 * Отличие Trap от обычных SNMP запросов:
 * - Trap отправляется УСТРОЙСТВОМ, а не менеджером
 * - Trap не требует ответа (кроме Inform)
 * - Trap асинхронные - приходят когда происходит событие
 * - Trap используют порт 162, а не 161
 */
@Service
public class SnmpTrapReceiverService {
    
    private static final Logger LOG = LoggerFactory.getLogger(SnmpTrapReceiverService.class);
    
    private Snmp snmp;
    private int trapPort = 162;  // Стандартный порт для SNMP Trap
    private boolean isListening = false;
    
    // Список слушателей Trap (можно добавить через addListener)
    private final List<TrapListener> listeners = new CopyOnWriteArrayList<>();
    
    /**
     * Интерфейс для обработки полученных Trap.
     */
    public interface TrapListener {
        /**
         * Вызывается при получении Trap.
         * 
         * @param trapData данные Trap (адрес, OID, VarBind)
         */
        void onTrapReceived(TrapData trapData);
    }
    
    /**
     * Данные Trap сообщения.
     */
    public static class TrapData {
        private final InetAddress sourceAddress;
        private final int sourcePort;
        private final String trapOid;  // OID события (например, linkDown, coldStart)
        private final int snmpVersion;
        private final List<VarBindData> varBinds;
        private final long timestamp;
        
        public TrapData(InetAddress sourceAddress, int sourcePort, String trapOid, 
                       int snmpVersion, List<VarBindData> varBinds) {
            this.sourceAddress = sourceAddress;
            this.sourcePort = sourcePort;
            this.trapOid = trapOid;
            this.snmpVersion = snmpVersion;
            this.varBinds = varBinds;
            this.timestamp = System.currentTimeMillis();
        }
        
        public InetAddress getSourceAddress() {
            return sourceAddress;
        }
        
        public int getSourcePort() {
            return sourcePort;
        }
        
        public String getTrapOid() {
            return trapOid;
        }
        
        public int getSnmpVersion() {
            return snmpVersion;
        }
        
        public List<VarBindData> getVarBinds() {
            return varBinds;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        @Override
        public String toString() {
            return String.format("TrapData{source=%s:%d, oid=%s, version=%d, vars=%d, time=%d}",
                    sourceAddress, sourcePort, trapOid, snmpVersion, varBinds.size(), timestamp);
        }
    }
    
    /**
     * Данные VarBind из Trap.
     */
    public static class VarBindData {
        private final String oid;
        private final String value;
        private final String syntax;
        
        public VarBindData(String oid, String value, String syntax) {
            this.oid = oid;
            this.value = value;
            this.syntax = syntax;
        }
        
        public String getOid() {
            return oid;
        }
        
        public String getValue() {
            return value;
        }
        
        public String getSyntax() {
            return syntax;
        }
        
        @Override
        public String toString() {
            return String.format("VarBind{oid=%s, value=%s, type=%s}", oid, value, syntax);
        }
    }
    
    /**
     * Инициализация сервиса при старте приложения.
     * Открывает UDP порт 162 и начинает слушать Trap.
     */
    @PostConstruct
    public void start() {
        try {
            LOG.info("Starting SNMP Trap Receiver on port {}", trapPort);
            
            // Создаем UDP транспорт для приема Trap
            TransportMapping<?> transport = new DefaultUdpTransportMapping(
                    new UdpAddress(trapPort)
            );
            
            // Создаем SNMP сессию
            snmp = new Snmp(transport);
            
            // Регистрируем протоколы для всех версий SNMP
            snmp.getMessageDispatcher().addMessageProcessingModel(new MPv1());
            snmp.getMessageDispatcher().addMessageProcessingModel(new MPv2c());
            snmp.getMessageDispatcher().addMessageProcessingModel(new MPv3());
            
            // Инициализируем USM для v3 (если нужна поддержка v3 Trap)
            SecurityProtocols.getInstance().addDefaultProtocols();
            SecurityModels.getInstance().addSecurityModel(new USM(SecurityProtocols.getInstance(), 
                    new OctetString(MPv3.createLocalEngineID()), 0));
            
            // Регистрируем CommandResponder - обработчик входящих Trap
            snmp.addCommandResponder(new CommandResponder() {
                @Override
                public void processPdu(CommandResponderEvent event) {
                    handleTrap(event);
                }
            });
            
            // Начинаем слушать
            snmp.listen();
            isListening = true;
            
            LOG.info("SNMP Trap Receiver started successfully on port {}", trapPort);
            
        } catch (IOException e) {
            LOG.error("Failed to start SNMP Trap Receiver", e);
            throw new RuntimeException("Cannot start Trap Receiver", e);
        }
    }
    
    /**
     * Останавливает сервис при завершении приложения.
     */
    @PreDestroy
    public void stop() {
        if (snmp != null && isListening) {
            try {
                LOG.info("Stopping SNMP Trap Receiver");
                snmp.close();
                isListening = false;
                LOG.info("SNMP Trap Receiver stopped");
            } catch (IOException e) {
                LOG.error("Error stopping Trap Receiver", e);
            }
        }
    }
    
    /**
     * Обрабатывает входящий Trap.
     * 
     * CommandResponderEvent содержит PDU с данными Trap.
     * Извлекаем информацию и передаем слушателям.
     */
    private void handleTrap(CommandResponderEvent event) {
        try {
            PDU pdu = event.getPDU();
            if (pdu == null) {
                LOG.warn("Received null PDU in trap");
                return;
            }
            
            // Определяем версию SNMP
            int version = event.getSecurityModel();
            String versionStr = "unknown";
            if (version == SnmpConstants.version1) {
                versionStr = "v1";
            } else if (version == SnmpConstants.version2c) {
                versionStr = "v2c";
            } else if (version == SnmpConstants.version3) {
                versionStr = "v3";
            }
            
            // Извлекаем адрес отправителя
            Address peerAddress = event.getPeerAddress();
            InetAddress sourceAddress = null;
            int sourcePort = 0;
            if (peerAddress instanceof UdpAddress) {
                UdpAddress udpAddress = (UdpAddress) peerAddress;
                sourceAddress = udpAddress.getInetAddress();
                sourcePort = udpAddress.getPort();
            }
            
            // Извлекаем OID Trap
            String trapOid = null;
            if (pdu.getType() == PDU.V1TRAP) {
                // SNMPv1 Trap имеет специфическую структуру
                V1TrapPdu v1Trap = (V1TrapPdu) pdu;
                trapOid = v1Trap.getEnterprise().toString();
            } else if (pdu.getType() == PDU.TRAP || pdu.getType() == PDU.V2TRAP) {
                // SNMPv2c/v3 Trap - OID события в первом VarBind
                if (pdu.getVariableBindings().size() > 0) {
                    VariableBinding firstVb = pdu.getVariableBindings().get(0);
                    trapOid = firstVb.getOid().toString();
                }
            } else if (pdu.getType() == PDU.INFORM) {
                // SNMP Inform - похож на Trap, но требует ответа
                if (pdu.getVariableBindings().size() > 0) {
                    VariableBinding firstVb = pdu.getVariableBindings().get(0);
                    trapOid = firstVb.getOid().toString();
                }
            }
            
            // Извлекаем все VarBind из Trap
            List<VarBindData> varBinds = new ArrayList<>();
            for (VariableBinding vb : pdu.getVariableBindings()) {
                VarBindData varBind = new VarBindData(
                        vb.getOid().toString(),
                        vb.getVariable().toString(),
                        vb.getVariable().getSyntaxString()
                );
                varBinds.add(varBind);
            }
            
            // Создаем объект с данными Trap
            TrapData trapData = new TrapData(
                    sourceAddress,
                    sourcePort,
                    trapOid != null ? trapOid : "unknown",
                    version,
                    varBinds
            );
            
            LOG.info("Received SNMP {} Trap from {}:{} - OID: {}, VarBinds: {}", 
                    versionStr, sourceAddress, sourcePort, trapOid, varBinds.size());
            
            // Передаем Trap всем зарегистрированным слушателям
            for (TrapListener listener : listeners) {
                try {
                    listener.onTrapReceived(trapData);
                } catch (Exception e) {
                    LOG.error("Error in trap listener", e);
                }
            }
            
            // Если это Inform (требует подтверждения), отправляем ответ
            if (pdu.getType() == PDU.INFORM) {
                sendInformResponse(event);
            }
            
        } catch (Exception e) {
            LOG.error("Error handling trap", e);
        }
    }
    
    /**
     * Отправляет ответ на SNMP Inform.
     * 
     * Inform отличается от Trap тем, что требует подтверждения получения.
     * Менеджер должен отправить Response PDU обратно устройству.
     */
    private void sendInformResponse(CommandResponderEvent event) {
        try {
            PDU requestPdu = event.getPDU();
            Address peerAddress = event.getPeerAddress();
            
            // Создаем Response PDU
            PDU responsePdu = new PDU();
            responsePdu.setType(PDU.RESPONSE);
            responsePdu.setRequestID(requestPdu.getRequestID());
            responsePdu.setErrorStatus(PDU.noError);
            responsePdu.setErrorIndex(0);
            
            // Копируем VarBind из запроса (для Inform это стандарт)
            for (VariableBinding vb : requestPdu.getVariableBindings()) {
                responsePdu.add(vb);
            }
            
            // Отправляем ответ
            snmp.respond(event.getPeerAddress(), event.getSecurityName(), 
                    event.getSecurityLevel(), responsePdu, event.getSecurityModel(), 
                    event.getContextName());
            
            LOG.debug("Sent Inform response to {}", peerAddress);
            
        } catch (IOException e) {
            LOG.error("Error sending Inform response", e);
        }
    }
    
    /**
     * Добавляет слушателя Trap.
     * 
     * @param listener обработчик Trap
     */
    public void addListener(TrapListener listener) {
        listeners.add(listener);
        LOG.info("Added trap listener, total listeners: {}", listeners.size());
    }
    
    /**
     * Удаляет слушателя Trap.
     */
    public void removeListener(TrapListener listener) {
        listeners.remove(listener);
        LOG.info("Removed trap listener, total listeners: {}", listeners.size());
    }
    
    /**
     * Проверяет, слушает ли сервис Trap.
     */
    public boolean isListening() {
        return isListening;
    }
    
    /**
     * Получает порт, на котором слушается Trap.
     */
    public int getTrapPort() {
        return trapPort;
    }
}






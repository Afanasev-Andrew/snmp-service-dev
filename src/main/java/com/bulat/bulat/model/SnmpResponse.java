package com.bulat.bulat.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Ответ от SNMP-устройства после выполнения запроса.
 * 
 * SNMP запрос (Get, GetNext, Walk) возвращает PDU (Protocol Data Unit) с результатами.
 * PDU содержит список VarBind (Variable Binding) - пары OID + значение.
 * 
 * Структура SNMP ответа:
 * - errorCode: код ошибки (0 = успех, другие = различные типы ошибок)
 * - errorMessage: текстовое описание ошибки (если есть)
 * - varBinds: список пар OID-значение, полученных от устройства
 */
public class SnmpResponse {
    private ErrorCode errorCode = ErrorCode.NONE;
    private String errorMessage;
    private List<VarBind> varBinds = new ArrayList<>();
    
    public SnmpResponse() {
    }
    
    public SnmpResponse(ErrorCode errorCode, String errorMessage) {
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }
    
    public boolean isSuccess() {
        return errorCode == ErrorCode.NONE;
    }
    
    // Getters and Setters
    public ErrorCode getErrorCode() {
        return errorCode;
    }
    
    public void setErrorCode(ErrorCode errorCode) {
        this.errorCode = errorCode;
    }
    
    public String getErrorMessage() {
        return errorMessage;
    }
    
    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
    
    public List<VarBind> getVarBinds() {
        return varBinds;
    }
    
    public void setVarBinds(List<VarBind> varBinds) {
        this.varBinds = varBinds;
    }
    
    /**
     * VarBind (Variable Binding) - это пара OID + значение.
     * Это основная единица данных в SNMP протоколе.
     */
    public static class VarBind {
        private String oid;      // OID объекта
        private String value;   // Значение объекта
        private String syntax;   // Тип данных SNMP (Counter32, Gauge32, OctetString и т.д.)
        
        public VarBind() {
        }
        
        public VarBind(String oid, String value, String syntax) {
            this.oid = oid;
            this.value = value;
            this.syntax = syntax;
        }
        
        public String getOid() {
            return oid;
        }
        
        public void setOid(String oid) {
            this.oid = oid;
        }
        
        public String getValue() {
            return value;
        }
        
        public void setValue(String value) {
            this.value = value;
        }
        
        public String getSyntax() {
            return syntax;
        }
        
        public void setSyntax(String syntax) {
            this.syntax = syntax;
        }
        
        @Override
        public String toString() {
            return String.format("VarBind{oid='%s', value='%s', syntax='%s'}", oid, value, syntax);
        }
    }
    
    /**
     * Коды ошибок SNMP операций.
     */
    public enum ErrorCode {
        NONE,           // Успешное выполнение
        TIMEOUT,       // Таймаут при ожидании ответа
        UNREACHABLE,   // Устройство недоступно (сеть)
        AUTH,          // Ошибка аутентификации (неверный community/пароль)
        SNMP,          // SNMP ошибка (noSuchName, badValue и т.д.)
        UNKNOWN        // Неизвестная ошибка
    }
}






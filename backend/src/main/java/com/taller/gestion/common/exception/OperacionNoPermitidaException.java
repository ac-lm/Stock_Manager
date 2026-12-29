package com.taller.gestion.common.exception;

public class OperacionNoPermitidaException extends RuntimeException {

    private final String codigo;

    public OperacionNoPermitidaException(String message) {
        this(message, null);
    }

    public OperacionNoPermitidaException(String message, String codigo) {
        super(message);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}

package br.com.startjob.acesso.core.domain.rhid;

/** CNPJ da empresa inválido para o RHID (ex.: CPF no campo CNPJ). Vira alerta, não erro bloqueante. */
public class CnpjEmpresaIgnoradoException extends RuntimeException {
    public CnpjEmpresaIgnoradoException(String message) {
        super(message);
    }
}

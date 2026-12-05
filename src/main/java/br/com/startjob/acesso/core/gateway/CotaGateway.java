package br.com.startjob.acesso.core.gateway;

import java.util.Map;

public interface CotaGateway {

    /**
     * Cota mensal em horas por pessoa (TB_COTAS).
     *
     * @param mes0 mês de 0 a 11, como o legado grava
     */
    Map<Long, Long> cotasDoMes(Long idCliente, int mes0, int ano);
}

package br.com.startjob.acesso.core.domain.equipamento;

import java.time.LocalDateTime;
import java.util.List;

/** Situação das catracas e câmeras do cliente, só para consulta (comandos ficam no desktop). */
public record SituacaoEquipamentos(LocalDateTime agora, List<Equipamento> catracas, List<Equipamento> cameras,
                                   long conectadas, long desconectadas, long semGiroUmaHora) {

    /**
     * @param estado     CONECTADA, DESCONECTADA, MONITORADA, SEM_SINAL (a estação parou de mandar batimento),
     *                   INFORMADA (câmera que a estação informou) ou DESCONHECIDO
     * @param giros24h   acessos liberados nas últimas 24 h
     * @param semGiroUmaHora sem acesso liberado há mais de 1 hora
     */
    public record Equipamento(String nome, String estacao, String estado, LocalDateTime ultimoGiro, long giros24h,
                              boolean semGiroUmaHora) {
    }
}

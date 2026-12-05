package br.com.startjob.acesso.core.domain.relatorio;

import java.time.LocalDateTime;

/** Passagem liberada de uma pessoa, usada para saber quem está dentro. */
public record EventoPresenca(Long idAcesso, Long idPedestre, String sentido, LocalDateTime data) {

    public boolean entrada() {
        return "ENTRADA".equalsIgnoreCase(sentido);
    }

    public boolean saida() {
        return "SAIDA".equalsIgnoreCase(sentido);
    }
}

package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;

public record ContagemResponse(String chave, long total, long liberados, long negados, long naoGirou) {

    public static ContagemResponse from(Contagem c) {
        return new ContagemResponse(c.chave(), c.total(), c.liberados(), c.negados(), c.naoGirou());
    }
}

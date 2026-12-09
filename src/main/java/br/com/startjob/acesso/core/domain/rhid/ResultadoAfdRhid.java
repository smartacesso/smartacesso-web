package br.com.startjob.acesso.core.domain.rhid;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/** Resumo de uma exportação de AFD (RhidAfdOperacaoResultDTO do legado). */
@Getter
public class ResultadoAfdRhid {
    private int totalDominios;
    private int totalArquivos;
    private int totalErros;
    private final List<String> mensagens = new ArrayList<>();

    public void addMensagem(String m) {
        mensagens.add(m);
    }

    public void incrementDominios() {
        totalDominios++;
    }

    public void incrementArquivos() {
        totalArquivos++;
    }

    public void incrementErros() {
        totalErros++;
    }
}

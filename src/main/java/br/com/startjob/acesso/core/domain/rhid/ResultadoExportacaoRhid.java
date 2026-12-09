package br.com.startjob.acesso.core.domain.rhid;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** Resumo de uma exportação de funcionários ao RHID (RhidOperacaoResultDTO do legado). */
@Getter
@Setter
public class ResultadoExportacaoRhid {
    private boolean completa;
    private boolean parcial;
    private int totalProcessados;
    private int totalCriados;
    private int totalAtualizados;
    private int totalPedestresCriados;
    private int totalPedestresAtualizados;
    private int totalErros;
    private int totalAvisos;
    private final List<String> mensagens = new ArrayList<>();

    public void addMensagem(String m) {
        mensagens.add(m);
    }

    public void incrementProcessados() {
        totalProcessados++;
    }

    public void incrementCriados() {
        totalCriados++;
    }

    public void incrementAtualizados() {
        totalAtualizados++;
    }

    public void incrementPedestresCriados() {
        totalPedestresCriados++;
    }

    public void incrementPedestresAtualizados() {
        totalPedestresAtualizados++;
    }

    public void incrementErros() {
        totalErros++;
    }

    public void incrementAvisos() {
        totalAvisos++;
    }

    public void absorver(ResultadoExportacaoRhid o) {
        totalProcessados += o.totalProcessados;
        totalCriados += o.totalCriados;
        totalAtualizados += o.totalAtualizados;
        totalPedestresCriados += o.totalPedestresCriados;
        totalPedestresAtualizados += o.totalPedestresAtualizados;
        totalErros += o.totalErros;
        totalAvisos += o.totalAvisos;
        mensagens.addAll(o.mensagens);
    }
}

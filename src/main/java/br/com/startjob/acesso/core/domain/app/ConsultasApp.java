package br.com.startjob.acesso.core.domain.app;

import java.time.LocalDateTime;
import java.util.List;

/** Linhas das listas do app (AppEJB do legado). */
public final class ConsultasApp {

    private ConsultasApp() {
    }

    public record Pagina<T>(List<T> itens, long total) {
    }

    public record AcessoApp(Long id, LocalDateTime data, String sentido, String nome, String local) {
    }

    public record EncomendaApp(Long id, LocalDateTime dataRecebimento, LocalDateTime dataRetirada, String tipo,
                               String codigoRastreio, String confirmaRetirada, String nomeQuemRetirou,
                               String documentoQuemRetirou, Long destinatarioId, String destinatarioNome) {
    }

    public record AvisoApp(Long id, String titulo, String descricao, LocalDateTime dataPublicacao, boolean temImagem) {
    }
}

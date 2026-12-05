package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.estacao.AvaliacaoSaude;
import br.com.startjob.acesso.core.domain.estacao.ResumoSaude;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.EstadoCatraca;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.Situacao;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/** Saúde das estações do cliente, a partir do último batimento de cada uma. */
@Component
@RequiredArgsConstructor
public class ConsultarSaudeEstacoesUseCase {

    private final EstacaoSaudeGateway gateway;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public ResumoSaude execute() {
        Long cliente = contextoRelatorio.exigir(WebPermissao.RELATORIO_SAUDE_VER).idCliente();
        LocalDateTime agora = LocalDateTime.now(clock);

        List<SaudeEstacao> estacoes = gateway.listar(cliente).stream()
                .map(b -> AvaliacaoSaude.avaliar(b, agora, clock.getZone()))
                .sorted(Comparator.comparing(SaudeEstacao::situacao)
                        .thenComparing(SaudeEstacao::nome, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return new ResumoSaude(
                agora,
                estacoes,
                contar(estacoes, Situacao.CRITICA),
                contar(estacoes, Situacao.SEM_SINAL),
                contar(estacoes, Situacao.ATENCAO),
                contar(estacoes, Situacao.OK),
                estacoes.stream().mapToLong(e -> e.catracas().size()).sum(),
                estacoes.stream().flatMap(e -> e.catracas().stream())
                        .filter(c -> c.estado() == EstadoCatraca.DESCONECTADA).count());
    }

    private static long contar(List<SaudeEstacao> estacoes, Situacao situacao) {
        return estacoes.stream().filter(e -> e.situacao() == situacao).count();
    }
}

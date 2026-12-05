package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.CalculoPermanencia;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioPermanencia;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.gateway.CotaGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Permanência no mês, como o RelatorioPermanenciaController do legado: só pedestres, um mês por vez,
 * cota mensal em horas de TB_COTAS.
 */
@Component
@RequiredArgsConstructor
public class RelatorioPermanenciaUseCase {

    private final AcessoConsultaGateway acessos;
    private final CotaGateway cotas;
    private final ContextoRelatorio contextoRelatorio;
    private final Clock clock;

    public RelatorioPermanencia execute(YearMonth mes, Long idEmpresa) {
        Long cliente = contextoRelatorio.exigir(WebPermissao.RELATORIO_PERMANENCIA_VER).idCliente();
        LocalDateTime agora = LocalDateTime.now(clock);
        YearMonth m = mes == null ? YearMonth.from(agora) : mes;
        if (m.isAfter(YearMonth.from(agora))) {
            throw new BusinessException("Escolha um mês que já começou.");
        }
        LocalDateTime inicio = m.atDay(1).atStartOfDay();
        LocalDateTime fimDoMes = m.plusMonths(1).atDay(1).atStartOfDay();
        LocalDateTime ate = fimDoMes.isBefore(agora) ? fimDoMes : agora;

        List<EventoPresenca> passagens = acessos.passagensLiberadas(cliente, inicio, ate, OrigemAcesso.PEDESTRE, idEmpresa);
        Map<Long, CalculoPermanencia.Tempo> tempos = CalculoPermanencia.porPessoa(passagens, ate);

        Map<Long, Long> umAcessoPorPessoa = new HashMap<>();
        for (EventoPresenca p : passagens) {
            umAcessoPorPessoa.putIfAbsent(p.idPedestre(), p.idAcesso());
        }
        Map<Long, LinhaAcesso> dados = new HashMap<>();
        for (LinhaAcesso l : acessos.linhasPorId(cliente, umAcessoPorPessoa.values())) {
            dados.put(l.idPedestre(), l);
        }
        Map<Long, Long> cotasHoras = cotas.cotasDoMes(cliente, m.getMonthValue() - 1, m.getYear());

        List<RelatorioPermanencia.Pessoa> pessoas = tempos.entrySet().stream()
                .map(e -> {
                    LinhaAcesso l = dados.get(e.getKey());
                    Long cota = cotasHoras.containsKey(e.getKey()) ? cotasHoras.get(e.getKey()) * 60 : null;
                    long minutos = e.getValue().minutos();
                    return new RelatorioPermanencia.Pessoa(e.getKey(), l == null ? null : l.nome(),
                            l == null ? null : l.matricula(), l == null ? null : l.empresa(), minutos, cota,
                            cota == null ? null : cota - minutos, e.getValue().semSaida());
                })
                .sorted(Comparator.comparingLong(RelatorioPermanencia.Pessoa::minutos).reversed()
                        .thenComparing(p -> p.nome() == null ? "" : p.nome()))
                .toList();
        return new RelatorioPermanencia(m, ate, pessoas, pessoas.stream().mapToLong(RelatorioPermanencia.Pessoa::minutos).sum());
    }
}

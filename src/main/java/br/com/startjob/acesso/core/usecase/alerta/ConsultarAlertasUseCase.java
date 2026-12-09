package br.com.startjob.acesso.core.usecase.alerta;

import br.com.startjob.acesso.core.domain.alerta.Alerta;
import br.com.startjob.acesso.core.domain.estacao.AvaliacaoSaude;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao;
import br.com.startjob.acesso.core.domain.permanencia.EntradaAberta;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.core.usecase.cadastroerro.CadastrosComErroUseCase;
import br.com.startjob.acesso.core.usecase.relatorio.ContextoRelatorio;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * Tela de alertas: estação fora ou com problema, relógio errado, cadastros com erro, aprovações pendentes (totem e
 * login do app) e pessoas há mais tempo que o limite de permanência. Cada grupo só aparece para quem tem a
 * permissão da tela que o resolve; um grupo que falhar não derruba os outros.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsultarAlertasUseCase {

    /** Acima disso o cursor do sincronismo e a regra de evento offline ficam errados (legado). */
    static final long DESVIO_RELOGIO_SEG = 120L;
    static final int LIMITE_PERMANENCIA_LISTADA = 20;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final ContextoRelatorio contexto;
    private final EstacaoSaudeGateway saude;
    private final CadastrosComErroUseCase cadastrosComErro;
    private final CadastroExternoGateway cadastrosExternos;
    private final AlertaPermanenciaGateway permanencia;
    private final Clock clock;

    public List<Alerta> listar() {
        ContextoRelatorio.Contexto ctx = contexto.exigir(WebPermissao.RELATORIO_SAUDE_VER,
                WebPermissao.CADASTRO_ERRO_VER, WebPermissao.APROVACAO_TOTEM_VER,
                WebPermissao.APROVACAO_LOGIN_APP_VER, WebPermissao.RELATORIO_PORTARIA_VER,
                WebPermissao.RELATORIO_PERMANENCIA_VER);
        Long cliente = ctx.idCliente();
        LocalDateTime agora = LocalDateTime.now(clock);
        List<Alerta> r = new ArrayList<>();
        if (ctx.tem(WebPermissao.RELATORIO_SAUDE_VER)) {
            grupo("estações", r, () -> estacoes(cliente, agora));
        }
        if (ctx.tem(WebPermissao.CADASTRO_ERRO_VER)) {
            grupo("cadastros com erro", r, () -> contagem("CADASTRO_ERRO", "ALTA", cadastrosComErro.contarNoCliente(cliente),
                    "cadastro(s) não chegaram às estações", "Reprocesse ou refaça os cadastros.", "/cadastros-erro"));
        }
        if (ctx.tem(WebPermissao.APROVACAO_TOTEM_VER)) {
            grupo("aprovações do totem", r, () -> contagem("APROVACAO_TOTEM", "MEDIA",
                    cadastrosExternos.countTotemPendentesByCliente(cliente), "visitante(s) do totem aguardando aprovação",
                    "Aprove ou recuse os cadastros feitos no totem.", "/aprovacoes-totem"));
        }
        if (ctx.tem(WebPermissao.APROVACAO_LOGIN_APP_VER)) {
            grupo("aprovações do app", r, () -> contagem("APROVACAO_LOGIN_APP", "MEDIA",
                    cadastrosExternos.countPendentesByClienteAndTipo(cliente, TipoCadastroExterno.APP_LOGIN),
                    "pedido(s) de acesso ao aplicativo", "Vincule cada pedido a um cadastro ou recuse.",
                    "/aprovacoes-login-app"));
        }
        if (ctx.tem(WebPermissao.RELATORIO_PORTARIA_VER) || ctx.tem(WebPermissao.RELATORIO_PERMANENCIA_VER)) {
            grupo("permanência", r, () -> permanencia(cliente, agora));
        }
        r.sort(Comparator.comparing((Alerta a) -> "ALTA".equals(a.severidade()) ? 0 : 1));
        return r;
    }

    private List<Alerta> estacoes(Long cliente, LocalDateTime agora) {
        List<Alerta> r = new ArrayList<>();
        for (SaudeEstacao e : saude.listar(cliente).stream()
                .map(b -> AvaliacaoSaude.avaliar(b, agora, clock.getZone())).toList()) {
            String nome = e.nome() != null && !e.nome().isBlank() ? e.nome() : "Estação " + e.idEstacao();
            switch (e.situacao()) {
                case CRITICA -> {
                    // O relógio vira alerta próprio; sem outro motivo, a estação não aparece duas vezes.
                    List<String> motivos = e.motivos().stream().filter(m -> !m.startsWith("Relógio")).toList();
                    if (!motivos.isEmpty()) {
                        r.add(new Alerta("ESTACAO", "ALTA", nome + " precisa de atenção", String.join("; ", motivos),
                                "/relatorios/saude", 1));
                    }
                }
                case SEM_SINAL -> r.add(new Alerta("ESTACAO", "ALTA", nome + " sem sinal",
                        "Último batimento há " + tempo(e.segundosSemBatimento()) + ".", "/relatorios/saude", 1));
                case ATENCAO -> r.add(new Alerta("ESTACAO", "MEDIA", nome + " com avisos",
                        String.join("; ", e.avisos()), "/relatorios/saude", 1));
                default -> {
                }
            }
            if (e.desvioRelogioSeg() != null && Math.abs(e.desvioRelogioSeg()) > DESVIO_RELOGIO_SEG) {
                r.add(new Alerta("RELOGIO", "ALTA", "Relógio errado em " + nome,
                        "O relógio do computador está " + tempo(Math.abs(e.desvioRelogioSeg()))
                                + (e.desvioRelogioSeg() > 0 ? " adiantado" : " atrasado")
                                + ". Acerte a hora do Windows: o sincronismo e o facial dependem dela.",
                        "/relatorios/saude", 1));
            }
        }
        return r;
    }

    private List<Alerta> permanencia(Long cliente, LocalDateTime agora) {
        String valor = permanencia.minutosPorCliente().get(cliente);
        int minutos;
        try {
            minutos = valor == null ? 0 : Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            minutos = 0;
        }
        if (minutos <= 0) {
            return List.of();
        }
        List<EntradaAberta> abertas = permanencia.entradasAbertas(cliente, agora.minusHours(24),
                agora.minusMinutes(minutos));
        if (abertas.isEmpty()) {
            return List.of();
        }
        String nomes = abertas.stream().limit(LIMITE_PERMANENCIA_LISTADA)
                .map(a -> (a.nome() == null ? "Sem nome" : a.nome()) + " (desde " + a.data().format(HORA) + ")")
                .reduce((x, y) -> x + ", " + y).orElse("");
        if (abertas.size() > LIMITE_PERMANENCIA_LISTADA) {
            nomes += " e mais " + (abertas.size() - LIMITE_PERMANENCIA_LISTADA);
        }
        return List.of(new Alerta("PERMANENCIA", "MEDIA",
                abertas.size() + " pessoa(s) no local há mais de " + tempo(minutos * 60L), nomes,
                "/relatorios/portaria", abertas.size()));
    }

    private static List<Alerta> contagem(String tipo, String severidade, long n, String sufixo, String detalhe,
                                         String link) {
        return n <= 0 ? List.of() : List.of(new Alerta(tipo, severidade, n + " " + sufixo, detalhe, link, n));
    }

    private static void grupo(String nome, List<Alerta> destino, Supplier<List<Alerta>> fonte) {
        try {
            destino.addAll(fonte.get());
        } catch (RuntimeException e) {
            log.warn("Alertas: falha ao consultar {}: {}", nome, e.getMessage(), e);
        }
    }

    static String tempo(long segundos) {
        Duration d = Duration.ofSeconds(segundos);
        if (d.toDays() > 0) {
            return d.toDays() + " dia(s)";
        }
        if (d.toHours() > 0) {
            return d.toHours() + " h" + (d.toMinutesPart() > 0 ? " " + d.toMinutesPart() + " min" : "");
        }
        if (d.toMinutes() > 0) {
            return d.toMinutes() + " min";
        }
        return segundos + " s";
    }
}

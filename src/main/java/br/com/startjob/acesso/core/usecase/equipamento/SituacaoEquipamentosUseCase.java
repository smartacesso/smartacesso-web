package br.com.startjob.acesso.core.usecase.equipamento;

import br.com.startjob.acesso.core.domain.equipamento.SituacaoEquipamentos;
import br.com.startjob.acesso.core.domain.equipamento.SituacaoEquipamentos.Equipamento;
import br.com.startjob.acesso.core.domain.estacao.AvaliacaoSaude;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.usecase.relatorio.NomesDeEquipamento;
import br.com.startjob.acesso.core.gateway.CamerasEstacaoGateway;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.core.usecase.relatorio.ContextoRelatorio;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Situação de cada catraca e câmera, como a tela de equipamentos do legado, mas só para consulta. A catraca vem
 * do último batimento da estação; o último giro vem dos acessos (últimos 30 dias). Equipamento que só aparece nos
 * acessos entra como DESCONHECIDO. Catracas pedem a permissão de equipamentos; câmeras, a de câmeras.
 */
@Component
@RequiredArgsConstructor
public class SituacaoEquipamentosUseCase {

    static final int DIAS_ULTIMO_GIRO = 30;

    private final ContextoRelatorio contexto;
    private final EstacaoSaudeGateway saude;
    private final AcessoConsultaGateway acessos;
    private final CamerasEstacaoGateway cameras;
    private final Clock clock;
    private final NomesDeEquipamento nomesDeEquipamento;

    public SituacaoEquipamentos execute() {
        ContextoRelatorio.Contexto ctx = contexto.exigir(WebPermissao.DISPOSITIVO_EQUIPAMENTOS_VER,
                WebPermissao.DISPOSITIVO_CAMERAS_VER);
        Long cliente = ctx.idCliente();
        LocalDateTime agora = LocalDateTime.now(clock);
        // O acesso guarda o código ("TopData Catraca 1 3570"); a estação informa a catraca pelo nome
        // ("LINEA ENTRADA"). Sem traduzir, a mesma catraca aparecia duas vezes: sem giro e como desconhecida.
        Map<String, String> nomesEquip = nomesDeEquipamento.doCliente(cliente);
        Map<String, LocalDateTime> giroPorNome = NomesDeEquipamento.renomearChaves(nomesEquip,
                acessos.ultimoGiroPorEquipamento(cliente, agora.minusDays(DIAS_ULTIMO_GIRO)),
                (a, b) -> a.isAfter(b) ? a : b);
        Map<String, LocalDateTime> ultimoGiro = porNome(giroPorNome);
        Map<String, Long> giros24h = porNome(NomesDeEquipamento.renomearChaves(nomesEquip,
                acessos.girosPorEquipamento(cliente, agora.minusHours(24)), Long::sum));
        List<SaudeEstacao> estacoes = saude.listar(cliente).stream()
                .map(b -> AvaliacaoSaude.avaliar(b, agora, clock.getZone())).toList();
        Set<String> vistos = new HashSet<>();

        List<Equipamento> catracas = new ArrayList<>();
        if (ctx.tem(WebPermissao.DISPOSITIVO_EQUIPAMENTOS_VER)) {
            for (SaudeEstacao e : estacoes) {
                boolean semSinal = e.situacao() == SaudeEstacao.Situacao.SEM_SINAL;
                for (SaudeEstacao.Catraca c : e.catracas()) {
                    vistos.add(chave(c.nome()));
                    catracas.add(equipamento(c.nome(), nomeEstacao(e),
                            semSinal ? "SEM_SINAL" : c.estado().name(), ultimoGiro, giros24h, agora));
                }
            }
        }
        List<Equipamento> listaCameras = new ArrayList<>();
        if (ctx.tem(WebPermissao.DISPOSITIVO_CAMERAS_VER)) {
            Map<Long, String> nomes = new HashMap<>();
            estacoes.forEach(e -> nomes.put(e.idEstacao(), nomeEstacao(e)));
            for (CamerasEstacaoGateway.Camera c : cameras.listar(cliente)) {
                String nome = c.nome() != null && !c.nome().isBlank() ? c.nome() : c.devIndex();
                vistos.add(chave(nome));
                listaCameras.add(equipamento(nome, nomes.getOrDefault(c.idEstacao(), "Estação " + c.idEstacao()),
                        "INFORMADA", ultimoGiro, giros24h, agora));
            }
        }
        if (ctx.tem(WebPermissao.DISPOSITIVO_EQUIPAMENTOS_VER)) {
            // Passou gente por ele, mas nenhuma estação o informa agora.
            giroPorNome.keySet().stream().filter(n -> !vistos.contains(chave(n)))
                    .forEach(n -> catracas.add(equipamento(n, null, "DESCONHECIDO", ultimoGiro, giros24h, agora)));
        }
        Comparator<Equipamento> ordem = Comparator.comparingInt((Equipamento q) -> prioridade(q.estado()))
                .thenComparing(q -> q.nome() == null ? "" : q.nome(), String.CASE_INSENSITIVE_ORDER);
        catracas.sort(ordem);
        listaCameras.sort(ordem);
        return new SituacaoEquipamentos(agora, catracas, listaCameras,
                catracas.stream().filter(c -> "CONECTADA".equals(c.estado())).count(),
                catracas.stream().filter(c -> "DESCONECTADA".equals(c.estado()) || "SEM_SINAL".equals(c.estado()))
                        .count(),
                catracas.stream().filter(Equipamento::semGiroUmaHora).count());
    }

    private static Equipamento equipamento(String nome, String estacao, String estado,
                                           Map<String, LocalDateTime> ultimoGiro, Map<String, Long> giros24h,
                                           LocalDateTime agora) {
        LocalDateTime giro = ultimoGiro.get(chave(nome));
        return new Equipamento(nome, estacao, estado, giro, giros24h.getOrDefault(chave(nome), 0L),
                giro == null || giro.isBefore(agora.minusHours(1)));
    }

    private static <T> Map<String, T> porNome(Map<String, T> m) {
        Map<String, T> r = new HashMap<>();
        m.forEach((k, v) -> r.put(chave(k), v));
        return r;
    }

    private static String chave(String nome) {
        return nome == null ? "" : nome.trim().toLowerCase(Locale.ROOT);
    }

    private static String nomeEstacao(SaudeEstacao e) {
        return e.nome() != null && !e.nome().isBlank() ? e.nome() : "Estação " + e.idEstacao();
    }

    private static int prioridade(String estado) {
        return switch (estado) {
            case "DESCONECTADA", "SEM_SINAL" -> 0;
            case "DESCONHECIDO", "MONITORADA" -> 1;
            default -> 2;
        };
    }
}

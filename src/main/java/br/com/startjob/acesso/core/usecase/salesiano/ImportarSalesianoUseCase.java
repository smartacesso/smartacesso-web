package br.com.startjob.acesso.core.usecase.salesiano;

import br.com.startjob.acesso.core.domain.salesiano.CadastroEducacional;
import br.com.startjob.acesso.core.domain.salesiano.RegrasSalesiano;
import br.com.startjob.acesso.core.domain.salesiano.TotvsEducacionalParser;
import br.com.startjob.acesso.core.gateway.SalesianoGateway;
import br.com.startjob.acesso.core.gateway.TotvsConsultaGateway;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Integração Salesiano (ImportarSalesianoTask do legado): lê do TOTVS RM Educacional alunos, funcionários e
 * responsáveis alterados desde a última importação e cria ou atualiza as pessoas. Cada coligada/filial é um
 * cliente (criado se não existir). Responsáveis ganham login no app (CPF) e ficam ligados aos alunos.
 *
 * <p>Importação completa (desde 2020, só ativos) na primeira vez e uma vez por dia logo depois da meia-noite;
 * nas outras, só o que mudou (ativos e inativos).
 */
@Slf4j
@Component
public class ImportarSalesianoUseCase {

    static final String SENTENCA = "RDC.API.002";
    static final DateTimeFormatter DATA_TOTVS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    static final LocalDateTime INICIO_COMPLETA = LocalDateTime.of(2020, 1, 1, 0, 0);

    private final TotvsConsultaGateway totvs;
    private final SalesianoGateway salesiano;
    private final Clock clock;
    private final String url;
    private final String usuario;
    private final String senha;
    private LocalDate ultimaCompleta;

    public record Resultado(int lidos, int gravados, int erros, boolean completa) {
    }

    public ImportarSalesianoUseCase(TotvsConsultaGateway totvs, SalesianoGateway salesiano, Clock clock,
                                    @Value("${smartacesso.salesiano.url:}") String url,
                                    @Value("${smartacesso.salesiano.usuario:}") String usuario,
                                    @Value("${smartacesso.salesiano.senha:}") String senha) {
        this.totvs = totvs;
        this.salesiano = salesiano;
        this.clock = clock;
        this.url = url;
        this.usuario = usuario;
        this.senha = senha;
    }

    public boolean configurado() {
        return !vazio(url) && !vazio(usuario) && !vazio(senha);
    }

    public synchronized Resultado importar() {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime ultima = salesiano.ultimaImportacao().orElse(null);
        boolean completa = ultima == null
                || (agora.toLocalTime().isBefore(LocalTime.of(0, 5)) && !agora.toLocalDate().equals(ultimaCompleta));
        String parametros = completa
                ? "$CODCOLIGADA=1;$DATAALTERACAO=" + DATA_TOTVS.format(INICIO_COMPLETA)
                        + ";$FILTRAR_STATUS=1;$FILTRAR_SITUACAO_FUNC=1"
                : "$CODCOLIGADA=1;$DATAALTERACAO=" + DATA_TOTVS.format(ultima)
                        + ";$FILTRAR_STATUS=0;$FILTRAR_SITUACAO_FUNC=0";
        List<CadastroEducacional> cadastros = TotvsEducacionalParser.parse(
                totvs.consultar(url, usuario, senha, "0", SENTENCA, "S", parametros));

        Map<String, Long> clientes = new HashMap<>();
        Map<String, Set<String>> alunosPorResponsavel = new HashMap<>();
        for (CadastroEducacional c : cadastros) {
            registrarResponsavel(c, alunosPorResponsavel);
        }
        int gravados = 0;
        int erros = 0;
        for (CadastroEducacional c : RegrasSalesiano.consolidarPorCpf(cadastros)) {
            try {
                if (gravar(c, clientes)) {
                    gravados++;
                }
            } catch (RuntimeException e) {
                erros++;
                log.warn("Salesiano: cadastro não gravado (matrícula {}): {}", c.matricula(), e.getMessage());
            }
        }
        vincularResponsaveis(alunosPorResponsavel);
        salesiano.gravarUltimaImportacao(agora);
        if (completa) {
            ultimaCompleta = agora.toLocalDate();
        }
        log.info("Salesiano: {} lido(s), {} gravado(s), {} erro(s), completa={}", cadastros.size(), gravados, erros,
                completa);
        return new Resultado(cadastros.size(), gravados, erros, completa);
    }

    private boolean gravar(CadastroEducacional c, Map<String, Long> clientes) {
        String tipo = RegrasSalesiano.tipo(c.origem());
        if (tipo == null || vazio(c.nome())) {
            log.warn("Salesiano: origem desconhecida ou sem nome (origem={}, matrícula {})", c.origem(), c.matricula());
            return false;
        }
        boolean responsavel = RegrasSalesiano.responsavel(tipo);
        Long cliente = cliente(c, clientes);
        boolean aluno = "ALUNO".equalsIgnoreCase(tipo);
        salesiano.salvarPessoa(cliente, new SalesianoGateway.Pessoa(
                c.nome().toUpperCase(),
                RegrasSalesiano.cpf(c.cpf()),
                c.genero(),
                RegrasSalesiano.permitido(c.codStatus()),
                RegrasSalesiano.matricula(c, responsavel),
                c.matricula(),
                responsavel ? RegrasSalesiano.numero(c.cpf()) : RegrasSalesiano.numero(c.matricula()),
                c.nomeColigada(),
                tipo,
                aluno ? semVazio(c.codTurma()) : null,
                aluno ? semVazio(c.curso()) : null,
                responsavel));
        return true;
    }

    private Long cliente(CadastroEducacional c, Map<String, Long> cache) {
        String coligada = String.valueOf(c.codColigada());
        String filial = String.valueOf(c.codFilial());
        return cache.computeIfAbsent(coligada + "|" + filial, k -> salesiano.cliente(coligada, filial)
                .orElseGet(() -> {
                    log.info("Salesiano: criando cliente da coligada {} filial {}", coligada, filial);
                    return salesiano.criarCliente(new SalesianoGateway.NovoCliente(c.nomeFilial(), c.cnpjFilial(),
                            coligada, filial, RegrasSalesiano.unidade(c.nomeColigada(), c.nomeFilial()), filial));
                }));
    }

    private static void registrarResponsavel(CadastroEducacional c, Map<String, Set<String>> mapa) {
        String tipo = RegrasSalesiano.tipo(c.origem());
        String cpf = RegrasSalesiano.cpf(c.cpf());
        if (!RegrasSalesiano.responsavel(tipo) || cpf == null || vazio(c.matricula())) {
            return;
        }
        mapa.computeIfAbsent(c.codColigada() + "|" + c.codFilial() + "|" + cpf, k -> new HashSet<>())
                .add(c.matricula().trim());
    }

    private void vincularResponsaveis(Map<String, Set<String>> mapa) {
        mapa.forEach((chave, matriculas) -> {
            String[] p = chave.split("\\|", 3);
            try {
                salesiano.cliente(p[0], p[1]).ifPresent(cliente ->
                        salesiano.vincularResponsavel(cliente, p[2], matriculas));
            } catch (RuntimeException e) {
                log.warn("Salesiano: não foi possível ligar responsável aos alunos: {}", e.getMessage());
            }
        });
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }

    private static String semVazio(String s) {
        return vazio(s) ? null : s.trim();
    }
}

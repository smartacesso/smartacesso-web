package br.com.startjob.acesso.core.usecase.rhid;

import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.FuncionarioExterno;
import br.com.startjob.acesso.core.domain.rhid.TotvsResultadoParser;
import br.com.startjob.acesso.core.gateway.TotvsConsultaGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * De onde vêm os funcionários (RhidFuncionarioFonteFactory do legado): TOTVS quando a URL está configurada,
 * senão a lista de teste do legado. Completa e incremental pedem ATIVO=0 (ativos e demitidos); a incremental
 * reconsulta o próprio dia da última exportação.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FonteFuncionariosRhid {

    static final LocalDate INICIO_PADRAO = LocalDate.of(2010, 1, 1);

    private final TotvsConsultaGateway totvs;

    public List<FuncionarioExterno> buscar(ConfigRhid c, boolean completa, LocalDate desde) {
        if (!c.temTotvs()) {
            return completa || desde == null ? mock() : mock().stream()
                    .filter(f -> f.getDataAlteracao() != null && !f.getDataAlteracao().toLocalDate().isBefore(desde))
                    .toList();
        }
        LocalDate dataIni = completa || desde == null ? dataInicioCompleta(c) : desde;
        String parametros = "DATA_INI=" + dataIni + ";ATIVO=0";
        log.info("Consultando TOTVS {}: {}", c.getCodSentencaTotvs(), parametros);
        try {
            List<FuncionarioExterno> r = TotvsResultadoParser.parse(totvs.consultar(c.getUrlTotvs(),
                    c.getUsuarioTotvs(), c.getSenhaTotvs(), c.getCodColigadaTotvs(), c.getCodSentencaTotvs(),
                    c.getCodSistemaTotvs(), parametros));
            log.info("TOTVS retornou {} funcionário(s): {}", r.size(), parametros);
            return r;
        } catch (RuntimeException e) {
            throw new IllegalStateException("Falha ao consultar funcionários TOTVS (" + parametros + "): "
                    + (e.getMessage() != null ? e.getMessage() : "erro desconhecido"), e);
        }
    }

    public String descricao(ConfigRhid c, boolean completa, LocalDate desde) {
        if (!c.temTotvs()) {
            return "Fonte: mock (configure URL TOTVS na configuração para produção)";
        }
        LocalDate dataIni = completa || desde == null ? dataInicioCompleta(c) : desde;
        String modo = completa ? "completa" : "incremental/parcial";
        return "Fonte: TOTVS " + c.getCodSentencaTotvs() + " — DATA_INI=" + dataIni + ", ATIVO=0 (modo " + modo + ")";
    }

    private static LocalDate dataInicioCompleta(ConfigRhid c) {
        return c.getDataInicioCompleta() != null ? c.getDataInicioCompleta() : INICIO_PADRAO;
    }

    /** RhidFuncionarioFonteMock do legado: cinco funcionários para o domínio de teste. */
    static List<FuncionarioExterno> mock() {
        List<FuncionarioExterno> l = new ArrayList<>();
        l.add(f("EXT001", "João da Silva", "22900423668", "922900423668", "MAT001", "direcional1",
                "16614075000879", "Horário Comercial", "Engenharia", null, 30, 30));
        l.add(f("EXT002", "Maria Oliveira", "13045678901", "913045678901", "MAT002", "direcional1",
                "16614075000879", "Horário ", "Engenharia", "CC Administrativo", 60, 60));
        l.add(f("EXT003", "Carlos Souza", "20345678901", "920345678901", "MAT003", "direcional1",
                "16614075000879", "Horário Comercial", null, null, 15, 1));
        l.add(f("EXT004", "Ana Paula Costa", "30456789012", "930456789012", "MAT004", "direcional2",
                "16614075000100", "Horário Comercial", null, null, 10, 0));
        l.add(f("EXT005", "Pedro Sem Domínio", "11144477735", "911144477735", "MAT005", null,
                "16614075000100", "Horário Comercial", null, null, 5, 0));
        return l;
    }

    private static FuncionarioExterno f(String id, String nome, String cpf, String pis, String matricula,
                                        String dominio, String cnpj, String horario, String depto, String centro,
                                        int admissao, int alteracao) {
        FuncionarioExterno f = new FuncionarioExterno();
        f.setIdExterno(id);
        f.setNome(nome.toUpperCase());
        f.setCpf(cpf);
        f.setPis(pis);
        f.setMatricula(matricula);
        f.setNomeDominio(dominio);
        f.setStatus(0);
        f.setCnpjEmpresa(cnpj);
        f.setNomeHorario(horario);
        f.setNomeDepartamento(depto);
        f.setNomeCentroCusto(centro);
        f.setDataAdmissao(LocalDateTime.now().minusDays(admissao));
        f.setDataAlteracao(LocalDateTime.now().minusDays(alteracao));
        return f;
    }
}

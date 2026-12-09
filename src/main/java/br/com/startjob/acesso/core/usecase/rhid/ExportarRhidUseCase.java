package br.com.startjob.acesso.core.usecase.rhid;

import br.com.startjob.acesso.core.domain.rhid.CatalogoRhid;
import br.com.startjob.acesso.core.domain.rhid.CnpjEmpresaIgnoradoException;
import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ConsolidadorCpf;
import br.com.startjob.acesso.core.domain.rhid.FuncionarioExterno;
import br.com.startjob.acesso.core.domain.rhid.IndicePessoasRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoExportacaoRhid;
import br.com.startjob.acesso.core.domain.rhid.RhidPayloads;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.domain.rhid.RhidSemDominioAcao;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.gateway.PedestreRhidGateway;
import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Exporta os funcionários da fonte externa (TOTVS) para o RHID, como o RhidIntegracaoEJB do legado:
 * consolida por CPF, aplica "somente quem utiliza ponto", grava pedestres se configurado, separa por domínio e,
 * em cada domínio, faz PUT (mapa local ou índice do RHID) ou POST, preservando cartão e credenciais; no fim,
 * força a ressincronização dos equipamentos onde houve escrita, salva o mapa e avança a última exportação.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExportarRhidUseCase {

    private final ConfiguracaoRhidGateway configs;
    private final PedestreRhidGateway pedestres;
    private final RhidApiGateway rhidApi;
    private final FonteFuncionariosRhid fonte;

    /** Rotina automática: exige exportação automática ligada e uma importação completa já feita. */
    public ResultadoExportacaoRhid automatica(Long configId) {
        ConfigRhid c = carregar(configId);
        if (!Boolean.TRUE.equals(c.getExportacaoAutomatica())) {
            throw new IllegalStateException("Exportação automática desativada para: " + c.getEmail());
        }
        if (c.getUltimaExportacao() == null) {
            throw new IllegalStateException("Importação completa pendente para " + c.getEmail()
                    + ". Execute manualmente antes da rotina automática.");
        }
        return exportar(c, false, null);
    }

    public ResultadoExportacaoRhid completa(Long configId) {
        return exportar(carregar(configId), true, null);
    }

    public ResultadoExportacaoRhid incremental(Long configId) {
        return exportar(carregar(configId), false, null);
    }

    public ResultadoExportacaoRhid parcial(Long configId, LocalDate desde) {
        if (desde == null) {
            throw new IllegalArgumentException("Informe a data inicial da importação parcial.");
        }
        return exportar(carregar(configId), false, desde);
    }

    private ConfigRhid carregar(Long configId) {
        if (configId == null) {
            throw new IllegalArgumentException("Informe a configuração RHID para exportação.");
        }
        return configs.carregar(configId)
                .orElseThrow(() -> new IllegalStateException("Configuração RHID não encontrada."));
    }

    ResultadoExportacaoRhid exportar(ConfigRhid c, boolean completa, LocalDate desdeParcial) {
        boolean parcial = !completa && desdeParcial != null;
        String modo = completa ? "completa" : parcial ? "parcial" : "incremental";
        ResultadoExportacaoRhid r = new ResultadoExportacaoRhid();
        r.setCompleta(completa);
        r.setParcial(parcial);
        if (c.getEmail() == null || c.getSenha() == null) {
            throw new IllegalStateException("E-mail e senha do RHID são obrigatórios.");
        }
        if (c.getDominios().isEmpty()) {
            throw new IllegalStateException("Informe ao menos um domínio RHID na configuração.");
        }
        log.info("Exportação RHID {} config={} email={}", modo, c.getId(), c.getEmail());
        LocalDate desde = parcial ? desdeParcial : c.getUltimaExportacao();
        List<FuncionarioExterno> brutos = fonte.buscar(c, completa, desde);
        List<FuncionarioExterno> funcionarios = ConsolidadorCpf.consolidar(brutos);
        int inativados = aplicarRegraUtilizaPonto(funcionarios, c);
        Map<String, Integer> mapa = configs.carregarMapa(c.getId());

        if (funcionarios == null || funcionarios.isEmpty()) {
            r.addMensagem("Nenhum funcionário retornado pela fonte externa para exportação " + modo + ".");
            configs.atualizarUltimaExportacao(c.getId(), maxAlteracao(brutos));
            return r;
        }
        r.addMensagem(fonte.descricao(c, completa, desde));
        r.addMensagem("Funcionários obtidos da API externa: " + brutos.size()
                + (brutos.size() != funcionarios.size() ? " (consolidados por CPF: " + funcionarios.size() + ")" : "")
                + (inativados > 0 ? " (inativados por não utilizar ponto: " + inativados + ")" : ""));
        if (Boolean.TRUE.equals(c.getSomenteQuemUtilizaPonto())) {
            r.addMensagem("Filtro ativo: quem não utiliza ponto é inativado no RHID se já existir; novos cadastros "
                    + "sem ponto não são criados. Demitidos (situação D) também são inativados.");
        }
        RhidSemDominioAcao semDominio = c.getSemDominioAcao() != null ? c.getSemDominioAcao()
                : RhidSemDominioAcao.IGNORAR;
        r.addMensagem("Domínios configurados: " + c.getDominios().size() + " (roteamento por nomeDominio; sem domínio: "
                + semDominio.getLabel() + ")");

        boolean persistir = Boolean.TRUE.equals(c.getPersistirPedestres());
        if (persistir) {
            if (c.getIdCliente() == null) {
                throw new IllegalStateException("Configuração RHID sem cliente vinculado.");
            }
            r.addMensagem("Persistência de pedestres ativa — cliente: " + c.getNomeCliente() + " (id="
                    + c.getIdCliente() + ").");
            for (FuncionarioExterno f : funcionarios) {
                try {
                    if (naoUtilizaPonto(f, c) && !pedestres.existe(c.getIdCliente(), f)) {
                        continue;
                    }
                    if (pedestres.gravar(c.getIdCliente(), f)) {
                        r.incrementPedestresCriados();
                    } else {
                        r.incrementPedestresAtualizados();
                    }
                } catch (CnpjEmpresaIgnoradoException e) {
                    alertaCnpj(f, null, r, e);
                }
            }
        }

        Map<String, List<FuncionarioExterno>> porDominio = new LinkedHashMap<>();
        c.getDominios().forEach(d -> porDominio.put(d, new ArrayList<>()));
        for (FuncionarioExterno f : funcionarios) {
            try {
                List<String> destinos = destinos(f, c.getDominios(), semDominio);
                if (destinos.isEmpty()) {
                    r.addMensagem("Funcionário " + f.getNome() + " (" + f.getIdExterno()
                            + ") ignorado: sem nomeDominio (configuração: " + semDominio.getLabel() + ").");
                }
                destinos.forEach(d -> porDominio.get(d).add(f));
            } catch (RuntimeException e) {
                if (persistir) {
                    throw e;
                }
                r.incrementErros();
                r.addMensagem("Funcionário " + f.getNome() + " (" + f.getIdExterno() + ") ignorado: " + e.getMessage());
            }
        }

        List<FuncionarioExterno> sincronizados = new ArrayList<>();
        int omitidos = 0;
        for (Map.Entry<String, List<FuncionarioExterno>> e : porDominio.entrySet()) {
            if (e.getValue().isEmpty()) {
                continue;
            }
            omitidos += dominio(c, e.getKey(), e.getValue(), mapa, sincronizados, persistir, r);
        }

        configs.salvarMapa(c.getId(), mapa);
        r.addMensagem("Mapa de sincronização salvo: " + mapa.size() + " vínculos (TB_CONFIG_RHID_MAPA).");
        if (omitidos > 0) {
            r.addMensagem("Cadastros omitidos no RHID (não utilizam ponto e ainda não existiam): " + omitidos + ".");
        }
        avancarUltimaExportacao(c.getId(), funcionarios, sincronizados, r);
        r.addMensagem("Exportação " + modo + " finalizada. Processados: " + r.getTotalProcessados()
                + ", criados: " + r.getTotalCriados() + ", atualizados: " + r.getTotalAtualizados()
                + (persistir ? ", pedestres criados: " + r.getTotalPedestresCriados() + ", pedestres atualizados: "
                + r.getTotalPedestresAtualizados() : "")
                + ", erros: " + r.getTotalErros() + ", avisos: " + r.getTotalAvisos() + ".");
        log.info("Exportação RHID {} config={} processados={} criados={} atualizados={} erros={} avisos={}", modo,
                c.getId(), r.getTotalProcessados(), r.getTotalCriados(), r.getTotalAtualizados(), r.getTotalErros(),
                r.getTotalAvisos());
        return r;
    }

    /** Um domínio: login, catálogo, índice, equipamentos e cada funcionário. Devolve os omitidos sem ponto. */
    private int dominio(ConfigRhid c, String dominio, List<FuncionarioExterno> lista, Map<String, Integer> mapa,
                        List<FuncionarioExterno> sincronizados, boolean persistir, ResultadoExportacaoRhid r) {
        r.addMensagem("Processando domínio: " + dominio + " (funcionários: " + lista.size() + ")");
        RhidApiGateway.Sessao rhid = rhidApi.abrir(c.urlBaseOuPadrao(), c.getEmail(), c.getSenha(), dominio);
        RhidApiGateway.Login login;
        try {
            login = rhid.login();
        } catch (RuntimeException e) {
            falhaRhid(persistir, r, "Não foi possível conectar ao RHID no domínio " + dominio + ": " + mensagem(e)
                    + ". Verifique conectividade com rhid.com.br (porta 443) e tente novamente.");
            return 0;
        }
        if (login.requerSelecaoDominio()) {
            falhaRhid(persistir, r, "Domínio '" + dominio
                    + "' inválido. Credenciais possuem múltiplos clientes RHID — confira o nome cadastrado.");
            return 0;
        }
        if (login.accessToken() == null || login.accessToken().isBlank()) {
            falhaRhid(persistir, r, "Login RHID falhou no domínio " + dominio + ": "
                    + (login.error() != null && !login.error().isBlank() ? login.error()
                    : "Token de acesso não retornado pelo RHID."));
            return 0;
        }
        CatalogoRhid catalogo;
        IndicePessoasRhid indice;
        try {
            catalogo = CatalogoRhid.carregar(rhid);
            r.addMensagem("Catálogo RHID carregado (" + dominio + "): " + catalogo.resumo());
            indice = IndicePessoasRhid.carregar(rhid);
            r.addMensagem("Índice de funcionários RHID carregado (" + dominio + "): " + indice.tamanho() + " por CPF");
        } catch (RuntimeException e) {
            falhaRhid(persistir, r, "Falha ao carregar catálogos RHID no domínio " + dominio + ": " + mensagem(e));
            return 0;
        }
        List<Integer> equipamentos;
        try {
            equipamentos = rhid.listarIdsEquipamentos();
            r.addMensagem("Equipamentos RHID (" + dominio + "): " + equipamentos.size() + " para force_ressync_all.");
        } catch (RuntimeException e) {
            equipamentos = List.of();
            r.addMensagem("Aviso: não foi possível listar equipamentos no domínio " + dominio
                    + " para ressincronização: " + mensagem(e));
        }

        int escritasAntes = r.getTotalCriados() + r.getTotalAtualizados();
        int omitidos = 0;
        for (FuncionarioExterno f : lista) {
            r.incrementProcessados();
            try {
                rhid.contexto("idExterno=" + f.getIdExterno());
                if (naoUtilizaPonto(f, c) && mapa.get(RhidRegras.chaveMapa(dominio, f.getIdExterno())) == null
                        && indice.buscar(f) == null) {
                    omitidos++;
                    sincronizados.add(f);
                    continue;
                }
                catalogo.aplicarIdsInternos(rhid, f);
                sincronizar(rhid, f, c, dominio, mapa, indice, r);
                sincronizados.add(f);
            } catch (CnpjEmpresaIgnoradoException e) {
                alertaCnpj(f, dominio, r, e);
            } catch (RuntimeException e) {
                if (persistir) {
                    throw e;
                }
                falhaFuncionario(f, dominio, mapa, sincronizados, r, e);
            } finally {
                rhid.contexto(null);
            }
        }
        if (r.getTotalCriados() + r.getTotalAtualizados() > escritasAntes) {
            ressincronizar(rhid, equipamentos, dominio, r);
        }
        return omitidos;
    }

    private void sincronizar(RhidApiGateway.Sessao rhid, FuncionarioExterno f, ConfigRhid c, String dominio,
                             Map<String, Integer> mapa, IndicePessoasRhid indice, ResultadoExportacaoRhid r) {
        if (f.getNome() == null || f.getNome().isBlank()) {
            throw new IllegalStateException("Nome obrigatório.");
        }
        if (!RhidRegras.possuiPisOuCpf(f)) {
            throw new IllegalStateException("Informe PIS ou CPF para exportação RHID.");
        }
        if (RhidRegras.normalizarCpf11(f.getCpf()) == null) {
            throw new IllegalStateException("CPF obrigatório e deve conter 11 dígitos para exportação RHID.");
        }
        if (f.getIdExterno() == null || f.getIdExterno().isBlank()) {
            throw new IllegalStateException("ID externo obrigatório.");
        }
        if (f.getIdCompany() == null) {
            throw new IllegalStateException(
                    "idCompany não resolvido — informe idCompany ou cnpjEmpresa (busca RHID somente por CNPJ).");
        }
        Integer id = mapa.get(RhidRegras.chaveMapa(dominio, f.getIdExterno()));
        if (id != null) {
            atualizar(rhid, f, dominio, mapa, indice, id, r);
            return;
        }
        id = indice.buscar(f);
        if (id != null) {
            atualizar(rhid, f, dominio, mapa, indice, id, r);
            r.addMensagem("Funcionário " + f.getNome() + " (" + f.getIdExterno() + ") já existia no RHID (id=" + id
                    + ") — atualizado e vinculado ao mapa.");
            return;
        }
        if (naoUtilizaPonto(f, c)) {
            return;
        }
        criar(rhid, f, dominio, mapa, indice, r);
    }

    private void atualizar(RhidApiGateway.Sessao rhid, FuncionarioExterno f, String dominio, Map<String, Integer> mapa,
                           IndicePessoasRhid indice, int idRhid, ResultadoExportacaoRhid r) {
        Map<String, Object> existente;
        try {
            existente = rhid.buscarPessoa(idRhid);
        } catch (RuntimeException e) {
            // Sem o GET, o PUT pode zerar o cartão: não atualiza.
            throw new IllegalStateException("Falha ao buscar pessoa id=" + idRhid
                    + " no RHID antes do PUT (preservação de cartão/credencial): " + mensagem(e), e);
        }
        rhid.atualizarPessoa(RhidPayloads.atualizarPessoa(f, idRhid, existente));
        mapa.put(RhidRegras.chaveMapa(dominio, f.getIdExterno()), idRhid);
        indice.registrar(f, idRhid);
        r.incrementAtualizados();
    }

    private void criar(RhidApiGateway.Sessao rhid, FuncionarioExterno f, String dominio, Map<String, Integer> mapa,
                       IndicePessoasRhid indice, ResultadoExportacaoRhid r) {
        if (f.getIdShift() == null) {
            throw new IllegalStateException(
                    "idShift não resolvido — informe id ou nomeHorario (catálogo shift.svc/a) para cadastro.");
        }
        try {
            Integer novo = rhid.cadastrarPessoa(RhidPayloads.criarPessoa(f));
            if (novo != null) {
                mapa.put(RhidRegras.chaveMapa(dominio, f.getIdExterno()), novo);
                indice.registrar(f, novo);
            }
            r.incrementCriados();
        } catch (RuntimeException e) {
            if (!RhidRegras.indicaFuncionarioJaExiste(e.getMessage())) {
                throw e;
            }
            Integer existente = indice.buscar(f);
            if (existente == null) {
                throw e;
            }
            atualizar(rhid, f, dominio, mapa, indice, existente, r);
            r.addMensagem("Funcionário " + f.getNome() + " (" + f.getIdExterno() + ") já existia no RHID (id="
                    + existente + ") — atualizado após tentativa de criação.");
        }
    }

    private static void ressincronizar(RhidApiGateway.Sessao rhid, List<Integer> equipamentos, String dominio,
                                       ResultadoExportacaoRhid r) {
        if (equipamentos.isEmpty()) {
            r.addMensagem("Aviso: nenhum equipamento no domínio " + dominio + " para force_ressync_all.");
            return;
        }
        int ok = 0;
        for (Integer id : equipamentos) {
            try {
                rhid.forcarRessincronizacao(id);
                ok++;
            } catch (RuntimeException e) {
                r.addMensagem("Aviso: force_ressync_all falhou no equipamento " + id + " (domínio " + dominio + "): "
                        + mensagem(e));
            }
        }
        r.addMensagem("force_ressync_all no domínio " + dominio + ": " + ok + "/" + equipamentos.size()
                + " equipamentos.");
    }

    /** Quem não bate ponto (com a opção ligada) vai como inativo; quem ainda não existe não é criado. */
    static int aplicarRegraUtilizaPonto(List<FuncionarioExterno> lista, ConfigRhid c) {
        if (lista == null || !Boolean.TRUE.equals(c.getSomenteQuemUtilizaPonto())) {
            return 0;
        }
        int n = 0;
        for (FuncionarioExterno f : lista) {
            if (Boolean.TRUE.equals(f.getUtilizaPonto())) {
                continue;
            }
            if (!Objects.equals(f.getStatus(), 0)) {
                n++;
            }
            f.setStatus(0);
        }
        return n;
    }

    private static boolean naoUtilizaPonto(FuncionarioExterno f, ConfigRhid c) {
        return Boolean.TRUE.equals(c.getSomenteQuemUtilizaPonto()) && !Boolean.TRUE.equals(f.getUtilizaPonto());
    }

    /** Pelo nomeDominio; sem ele, todos ou nenhum (configuração). Domínio desconhecido é erro. */
    static List<String> destinos(FuncionarioExterno f, List<String> dominios, RhidSemDominioAcao acao) {
        if (f.getNomeDominio() != null && !f.getNomeDominio().isBlank()) {
            String alvo = f.getNomeDominio().trim();
            return dominios.stream().filter(alvo::equalsIgnoreCase).findFirst().map(List::of)
                    .orElseThrow(() -> new IllegalStateException(
                            "Domínio '" + alvo + "' não está cadastrado na configuração RHID."));
        }
        return acao == RhidSemDominioAcao.ENVIAR_TODOS ? new ArrayList<>(dominios) : List.of();
    }

    /** Com erro bloqueante não avança; senão, a maior data de alteração do que foi sincronizado (ou hoje). */
    private void avancarUltimaExportacao(Long configId, List<FuncionarioExterno> consultados,
                                         List<FuncionarioExterno> sincronizados, ResultadoExportacaoRhid r) {
        if (r.getTotalErros() > 0) {
            r.addMensagem("ultimaExportacao não atualizada devido a erros bloqueantes — a próxima incremental "
                    + "reprocessará os pendentes.");
            return;
        }
        if (!sincronizados.isEmpty()) {
            configs.atualizarUltimaExportacao(configId, maxAlteracao(sincronizados));
            if (r.getTotalAvisos() > 0) {
                r.addMensagem("ultimaExportacao avançada com base em " + sincronizados.size()
                        + " funcionário(s) sincronizado(s); " + r.getTotalAvisos()
                        + " aviso(s) não bloqueante(s) permanecem no log.");
            }
            return;
        }
        if (consultados == null || consultados.isEmpty()) {
            configs.atualizarUltimaExportacao(configId, maxAlteracao(consultados));
            return;
        }
        if (r.getTotalAvisos() > 0) {
            r.addMensagem("ultimaExportacao não avançada — nenhum funcionário sincronizado com sucesso nesta execução.");
        }
    }

    static LocalDate maxAlteracao(List<FuncionarioExterno> lista) {
        LocalDate max = null;
        if (lista != null) {
            for (FuncionarioExterno f : lista) {
                if (f.getDataAlteracao() != null) {
                    LocalDate d = f.getDataAlteracao().toLocalDate();
                    if (max == null || d.isAfter(max)) {
                        max = d;
                    }
                }
            }
        }
        return max != null ? max : LocalDate.now();
    }

    private static void falhaRhid(boolean persistir, ResultadoExportacaoRhid r, String mensagem) {
        if (persistir) {
            throw new IllegalStateException(mensagem);
        }
        r.incrementErros();
        r.addMensagem(mensagem);
    }

    private static void falhaFuncionario(FuncionarioExterno f, String dominio, Map<String, Integer> mapa,
                                         List<FuncionarioExterno> sincronizados, ResultadoExportacaoRhid r,
                                         RuntimeException e) {
        String m = mensagem(e);
        if (RhidRegras.indicaErroNaoBloqueante(m)) {
            r.incrementAvisos();
            r.addMensagem("Aviso — funcionário " + f.getNome() + " (" + f.getIdExterno() + ") no domínio " + dominio
                    + ": " + m);
            if (mapa.get(RhidRegras.chaveMapa(dominio, f.getIdExterno())) != null) {
                sincronizados.add(f);
            }
            if (m.toLowerCase().contains("limite de funcion")) {
                r.addMensagem("Limite de licença RHID no cadastro de " + f.getIdExterno()
                        + " — demais funcionários do lote continuam sendo processados.");
            }
            return;
        }
        r.incrementErros();
        r.addMensagem("Erro no funcionário " + f.getNome() + " (" + f.getIdExterno() + ") no domínio " + dominio
                + ": " + m);
        log.warn("RHID: funcionário não sincronizado domínio={} idExterno={} erro={}", dominio, f.getIdExterno(), m);
    }

    private static void alertaCnpj(FuncionarioExterno f, String dominio, ResultadoExportacaoRhid r,
                                   CnpjEmpresaIgnoradoException e) {
        String m = "Alerta — funcionário " + f.getNome() + " (" + f.getIdExterno() + ")"
                + (dominio != null ? " no domínio " + dominio : "") + ": " + e.getMessage();
        r.addMensagem(m);
        log.warn(m);
    }

    private static String mensagem(RuntimeException e) {
        return e.getMessage() != null ? e.getMessage() : "erro desconhecido";
    }
}

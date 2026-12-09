package br.com.startjob.acesso.core.usecase.rhid;

import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoAfdRhid;
import br.com.startjob.acesso.core.domain.rhid.ResultadoExportacaoRhid;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdModoEscrita;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdTipo;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.domain.rhid.RhidSemDominioAcao;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tela de configuração RHID da web (CadastroRhidConfigController e ConsultaRhidConfigController do legado):
 * uma configuração por cliente, com domínios, fonte TOTVS, rotina automática e AFD, e os botões de importação
 * completa, incremental, parcial e de AFD. Senhas nunca voltam para a tela.
 */
@Component
@RequiredArgsConstructor
public class ConfiguracaoRhidUseCase {

    private final ConfiguracaoRhidGateway configs;
    private final ExportarRhidUseCase exportar;
    private final ExportarAfdRhidUseCase afd;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public List<ConfigRhid> listar() {
        return configs.doCliente(cliente(WebPermissao.CONFIG_RHID_VER)).stream().map(ConfiguracaoRhidUseCase::semSenhas)
                .toList();
    }

    public ConfigRhid obter(Long id) {
        return semSenhas(daTela(cliente(WebPermissao.CONFIG_RHID_VER), id));
    }

    public ConfigRhid salvar(ConfigRhid d) {
        Long cliente = cliente(WebPermissao.CONFIG_RHID_EDITAR);
        if (d == null) {
            throw new BusinessException("Configuração RHID não informada.");
        }
        d.setIdCliente(cliente);
        String email = d.getEmail() == null ? null : d.getEmail().trim().toLowerCase(Locale.ROOT);
        if (email == null || email.isEmpty()) {
            throw new BusinessException("Informe o e-mail de acesso ao RHID.");
        }
        d.setEmail(email);
        ConfigRhid atual = d.getId() == null ? null : daTela(cliente, d.getId());
        if ((d.getSenha() == null || d.getSenha().isBlank()) && (atual == null || atual.getSenha() == null)) {
            throw new BusinessException("Informe a senha de acesso ao RHID.");
        }
        for (ConfigRhid outra : configs.doCliente(cliente)) {
            if (!outra.getId().equals(d.getId())) {
                throw new BusinessException(email.equalsIgnoreCase(outra.getEmail())
                        ? "Já existe uma configuração RHID cadastrada para o e-mail informado neste cliente."
                        : "Este cliente já possui uma configuração RHID cadastrada. Edite a configuração existente.");
            }
        }
        List<String> dominios = new ArrayList<>();
        for (String dom : d.getDominios() == null ? List.<String>of() : d.getDominios()) {
            if (dom == null || dom.isBlank()) {
                throw new BusinessException("Todos os domínios devem possuir um nome válido.");
            }
            dominios.add(dom.trim());
        }
        if (dominios.isEmpty()) {
            throw new BusinessException("Informe ao menos um domínio RHID. O login na API exige o parâmetro domain.");
        }
        d.setDominios(dominios);
        validarTotvs(d, atual);
        padroes(d);
        validarAutomatica(d);
        validarAfd(d);
        return obterSemPermissao(cliente, configs.salvarCompleta(d));
    }

    public void excluir(Long id) {
        if (!configs.excluir(cliente(WebPermissao.CONFIG_RHID_EDITAR), id)) {
            throw new BusinessException("Configuração RHID não encontrada.");
        }
    }

    /** modo: COMPLETA, INCREMENTAL ou PARCIAL (com a data). */
    public ResultadoExportacaoRhid importar(Long id, String modo, LocalDate desde) {
        daTela(cliente(WebPermissao.CONFIG_RHID_EDITAR), id);
        try {
            return switch (modo == null ? "INCREMENTAL" : modo.toUpperCase(Locale.ROOT)) {
                case "COMPLETA" -> exportar.completa(id);
                case "PARCIAL" -> exportar.parcial(id, desde);
                case "INCREMENTAL" -> exportar.incremental(id);
                default -> throw new BusinessException("Modo inválido. Use COMPLETA, INCREMENTAL ou PARCIAL.");
            };
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new BusinessException(e.getMessage());
        }
    }

    public ResultadoAfdRhid exportarAfd(Long id, LocalDate ini, LocalDate fim) {
        daTela(cliente(WebPermissao.CONFIG_RHID_EDITAR), id);
        try {
            return afd.exportar(id, ini, fim);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new BusinessException(e.getMessage());
        }
    }

    private ConfigRhid obterSemPermissao(Long cliente, Long id) {
        return semSenhas(daTela(cliente, id));
    }

    private ConfigRhid daTela(Long cliente, Long id) {
        return configs.carregar(id).filter(c -> cliente.equals(c.getIdCliente()))
                .orElseThrow(() -> new BusinessException("Configuração RHID não encontrada."));
    }

    private static void validarTotvs(ConfigRhid d, ConfigRhid atual) {
        if (!d.temTotvs()) {
            return;
        }
        if (d.getUsuarioTotvs() == null || d.getUsuarioTotvs().isBlank()) {
            throw new BusinessException("Informe o usuário TOTVS quando a URL wsConsultaSQL estiver preenchida.");
        }
        boolean temSenha = d.getSenhaTotvs() != null && !d.getSenhaTotvs().isBlank()
                || atual != null && atual.getSenhaTotvs() != null && !atual.getSenhaTotvs().isBlank();
        if (!temSenha) {
            throw new BusinessException("Informe a senha TOTVS quando a URL wsConsultaSQL estiver preenchida.");
        }
        if (d.getHoraExecucaoAutomatica() != null
                && (d.getHoraExecucaoAutomatica() < 0 || d.getHoraExecucaoAutomatica() > 23)) {
            throw new BusinessException("Hora de execução automática deve estar entre 0 e 23.");
        }
    }

    private static void validarAutomatica(ConfigRhid d) {
        if (!Boolean.TRUE.equals(d.getExportacaoAutomatica())) {
            return;
        }
        Integer i = d.getIntervaloMinutos();
        if (i != null && i >= ConfigRhid.INTERVALO_MINUTOS_MINIMO) {
            return;
        }
        if (RhidRegras.resolverHoras(d.getHorasExecucaoAutomatica(), d.getHoraExecucaoAutomatica(),
                ConfigRhid.HORA_EXECUCAO_PADRAO).isEmpty()) {
            throw new BusinessException("Informe o intervalo em minutos (mínimo " + ConfigRhid.INTERVALO_MINUTOS_MINIMO
                    + ") para exportação automática de funcionários.");
        }
    }

    private static void validarAfd(ConfigRhid d) {
        if (!Boolean.TRUE.equals(d.getAfdExportacaoAutomatica())) {
            return;
        }
        if (d.getAfdCaminhoDestino() == null || d.getAfdCaminhoDestino().isBlank()) {
            throw new BusinessException(
                    "Informe o caminho de destino do arquivo AFD quando a exportação automática estiver ativa.");
        }
        if (RhidRegras.parseHoras(d.getAfdHorasExecucao()).isEmpty()) {
            throw new BusinessException("Informe ao menos um horário (0-23) para exportação automática do AFD.");
        }
    }

    /** prepararValoresPadrao do legado. */
    private static void padroes(ConfigRhid d) {
        if (d.getUrlBase() == null || d.getUrlBase().isBlank()) {
            d.setUrlBase(ConfigRhid.URL_BASE_PADRAO);
        }
        if (d.getIntervaloMinutos() == null) {
            d.setIntervaloMinutos(ConfigRhid.INTERVALO_MINUTOS_PADRAO);
        }
        if (d.getHoraExecucaoAutomatica() == null) {
            d.setHoraExecucaoAutomatica(ConfigRhid.HORA_EXECUCAO_PADRAO);
        }
        if (d.getHorasExecucaoAutomatica() == null || d.getHorasExecucaoAutomatica().isBlank()) {
            d.setHorasExecucaoAutomatica(String.valueOf(d.getHoraExecucaoAutomatica()));
        }
        d.setExportacaoAutomatica(Boolean.TRUE.equals(d.getExportacaoAutomatica()));
        d.setPersistirPedestres(Boolean.TRUE.equals(d.getPersistirPedestres()));
        d.setSomenteQuemUtilizaPonto(Boolean.TRUE.equals(d.getSomenteQuemUtilizaPonto()));
        if (d.getSemDominioAcao() == null) {
            d.setSemDominioAcao(RhidSemDominioAcao.ENVIAR_TODOS);
        }
        if (d.getCodColigadaTotvs() == null || d.getCodColigadaTotvs().isBlank()) {
            d.setCodColigadaTotvs("1");
        }
        if (d.getCodSentencaTotvs() == null || d.getCodSentencaTotvs().isBlank()) {
            d.setCodSentencaTotvs("API.PTO.001");
        }
        if (d.getCodSistemaTotvs() == null || d.getCodSistemaTotvs().isBlank()) {
            d.setCodSistemaTotvs("A");
        }
        d.setAfdExportacaoAutomatica(Boolean.TRUE.equals(d.getAfdExportacaoAutomatica()));
        if (d.getAfdHorasExecucao() == null || d.getAfdHorasExecucao().isBlank()) {
            d.setAfdHorasExecucao("22");
        }
        if (d.getAfdTipo() == null) {
            d.setAfdTipo(RhidAfdTipo.PORTARIA_1510);
        }
        if (d.getAfdModoEscrita() == null) {
            d.setAfdModoEscrita(RhidAfdModoEscrita.SOBRESCREVER);
        }
        if (d.getAfdIdsEmpresas() == null || d.getAfdIdsEmpresas().isBlank()) {
            d.setAfdIdsEmpresas("[1]");
        }
    }

    private static ConfigRhid semSenhas(ConfigRhid c) {
        c.setSenha(null);
        c.setSenhaTotvs(null);
        return c;
    }

    private Long cliente(WebPermissao permissao) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(permissao.getCodigo())) {
            throw new BusinessException("Você não possui permissão para esta ação.");
        }
        return usuario.getCliente().getId();
    }
}

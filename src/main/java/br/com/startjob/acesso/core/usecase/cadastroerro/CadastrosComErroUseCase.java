package br.com.startjob.acesso.core.usecase.cadastroerro;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.pedestre.ExcluirPedestreUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Cadastros internos que falharam ao gravar ou ao enviar a face (TB_CADASTRO_EXTERNO em ERRO), como o
 * CadastroErroService e o CadastroErroReprocessamentoService do legado.
 *
 * <p>Reprocessar reenvia às estações os que já têm pessoa gravada; só funciona com a estação
 * conectada. Descartar exclui (logicamente) a pessoa criada pela metade.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CadastrosComErroUseCase {

    static final String MOTIVO_FALHA_REENVIO = "Reprocessamento: falha no envio às estações (desktop ou equipamento).";

    private final CadastroExternoGateway cadastros;
    private final PedestreGateway pedestres;
    private final ParametroGateway parametros;
    private final DesktopSyncGateway desktopSync;
    private final ExcluirPedestreUseCase excluirPedestre;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    /**
     * @param origem "Cadastro completo" ou "Cadastro simplificado"
     * @param podeReprocessar se já existe pessoa gravada para reenviar
     */
    public record CadastroComErro(Long id, LocalDateTime criadoEm, String origem, Long idPedestre,
                                  TipoPedestre tipoPedestre, String nome, String cpf, String empresa,
                                  String motivo, boolean podeReprocessar, byte[] foto) {
    }

    /**
     * @param semConexao nenhuma estação do cliente estava conectada para receber
     * @param ignorados sem pessoa gravada (só dá para refazer ou descartar)
     */
    public record ResultadoReprocessamento(int total, int sucesso, int falhas, int semConexao, int ignorados) {
    }

    public List<CadastroComErro> listar() {
        return listarNoCliente(exigirVer());
    }

    /** Variantes "no cliente": sem a permissão web, para o desktop da portaria (cadastros-erro do legado). */
    public List<CadastroComErro> listarNoCliente(Long cliente) {
        return cadastros.findErrosInternosByCliente(cliente).stream().map(CadastrosComErroUseCase::paraLinha).toList();
    }

    public long contar() {
        return contarNoCliente(exigirVer());
    }

    public long contarNoCliente(Long cliente) {
        return cadastros.findErrosInternosByCliente(cliente).size();
    }

    public ResultadoReprocessamento reprocessar() {
        return reprocessarNoCliente(exigirVer());
    }

    public ResultadoReprocessamento reprocessarNoCliente(Long cliente) {
        List<CadastroExterno> erros = cadastros.findErrosInternosByCliente(cliente);
        if (erros.isEmpty()) {
            return new ResultadoReprocessamento(0, 0, 0, 0, 0);
        }
        int sucesso = 0, falhas = 0, semConexao = 0, ignorados = 0;
        boolean conectado = desktopSync.isClienteConectado(cliente);
        boolean facial = clienteTemFacial(cliente);
        for (CadastroExterno erro : erros) {
            Long idPedestre = erro.getPedestre() == null ? null : erro.getPedestre().getId();
            if (idPedestre == null) {
                ignorados++;
                continue;
            }
            if (!conectado) {
                semConexao++;
                continue;
            }
            Pedestre pedestre = pedestres.findById(idPedestre).orElse(null);
            if (pedestre == null || Boolean.TRUE.equals(pedestre.getRemovido())) {
                ignorados++;
                continue;
            }
            try {
                ResultadoSyncDesktop r = desktopSync.notificarCadastro(pedestre, facial, true);
                if (r.entregaOkParaFluxo(facial)) {
                    resolver(erro, StatusCadastroExterno.PROCESSADO, null);
                    sucesso++;
                } else {
                    erro.setObservacaoTotem(MOTIVO_FALHA_REENVIO);
                    cadastros.save(erro);
                    falhas++;
                }
            } catch (RuntimeException e) {
                log.warn("Falha ao reprocessar cadastro com erro id={}: {}", erro.getId(), e.getMessage());
                falhas++;
            }
        }
        log.info("Reprocessamento de cadastros com erro: cliente={} total={} ok={} falhas={} semConexao={} ignorados={}",
                cliente, erros.size(), sucesso, falhas, semConexao, ignorados);
        return new ResultadoReprocessamento(erros.size(), sucesso, falhas, semConexao, ignorados);
    }

    @Transactional
    public void descartar(Long id) {
        descartarNoCliente(exigirVer(), id);
    }

    @Transactional
    public void descartarNoCliente(Long cliente, Long id) {
        CadastroExterno erro = buscar(id, cliente);
        Long idPedestre = erro.getPedestre() == null ? null : erro.getPedestre().getId();
        if (idPedestre != null && pedestres.findById(idPedestre).filter(p -> !Boolean.TRUE.equals(p.getRemovido())).isPresent()) {
            // Mesma exclusão lógica da lista (permissão de excluir e aviso às estações).
            excluirPedestre.execute(idPedestre);
        }
        resolver(erro, StatusCadastroExterno.RECUSADO, "Descartado pelo operador");
    }

    private void resolver(CadastroExterno erro, StatusCadastroExterno status, String motivo) {
        erro.setStatusCadastroExterno(status);
        erro.setDataDecisao(LocalDateTime.now());
        erro.setRemovido(true);
        erro.setDataRemovido(LocalDateTime.now());
        if (motivo != null) {
            erro.setMotivoRecusa(motivo);
        }
        cadastros.save(erro);
    }

    private CadastroExterno buscar(Long id, Long cliente) {
        return cadastros.findErrosInternosByCliente(cliente).stream()
                .filter(c -> c.getId().equals(id)).findFirst()
                .orElseThrow(() -> new BusinessException("Cadastro com erro não encontrado ou já tratado."));
    }

    private static CadastroComErro paraLinha(CadastroExterno c) {
        Pedestre p = c.getPedestre();
        String nome = p != null && p.getNome() != null ? p.getNome() : c.getNomeVisitante();
        String cpf = p != null && p.getCpf() != null ? p.getCpf() : c.getCpfVisitante();
        return new CadastroComErro(c.getId(), c.getDataCriacao(),
                c.getTipo() == TipoCadastroExterno.CADASTRO_INTERNO_SIMPLIFICADO ? "Cadastro simplificado" : "Cadastro completo",
                p == null ? null : p.getId(), p == null ? null : p.getTipo(), nome, cpf,
                c.getEmpresa() != null ? c.getEmpresa().getNome() : null,
                c.getObservacaoTotem(), p != null && p.getId() != null, c.getPrimeiraFoto());
    }

    private boolean clienteTemFacial(Long cliente) {
        List<Parametro> lista = parametros.findAllByCliente(cliente);
        for (Parametro p : lista == null ? List.<Parametro>of() : lista) {
            if (p != null && p.getNome() != null
                    && ParametroCatalogo.ENVIO_FACIAL.getNomePersistido()
                    .equals(ParametroCatalogo.normalizarNomeLegado(p.getNome()))) {
                return Boolean.TRUE.equals(ParametroCatalogo.ENVIO_FACIAL.converterPersistidoParaTipado(p.getValor()));
            }
        }
        return Boolean.TRUE.equals(ParametroCatalogo.ENVIO_FACIAL.converterPersistidoParaTipado(
                ParametroCatalogo.ENVIO_FACIAL.getValorPadraoPersistido()));
    }

    private Long exigirVer() {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(WebPermissao.CADASTRO_ERRO_VER.getCodigo())) {
            throw new BusinessException("Você não possui permissão para ver os cadastros com erro.");
        }
        return usuario.getCliente().getId();
    }
}

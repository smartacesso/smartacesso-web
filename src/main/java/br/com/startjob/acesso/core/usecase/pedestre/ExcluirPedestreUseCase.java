package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Component
public class ExcluirPedestreUseCase {

    private final PedestreGateway pedestreGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final ParametroGateway parametroGateway;
    private final DesktopSyncGateway desktopSyncGateway;

    @Transactional
    public void execute(Long idPedestre) {
        if (idPedestre == null) {
            throw new BusinessException("Identificador do pedestre não informado.");
        }

        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        Pedestre pedestreExistente = pedestreGateway.findById(idPedestre)
                .orElseThrow(() -> new BusinessException("Pedestre não encontrado."));

        if (Boolean.TRUE.equals(pedestreExistente.getRemovido())) {
            throw new BusinessException("Pedestre não encontrado.");
        }

        Long idClienteLogado = usuarioLogado.getCliente().getId();
        if (pedestreExistente.getCliente() == null
                || !pedestreExistente.getCliente().getId().equals(idClienteLogado)) {
            throw new BusinessException("O pedestre não pertence ao seu cliente.");
        }

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (pedestreExistente.isVisitante()) {
            if (!permissoes.contains(WebPermissao.VISITANTE_EXCLUIR.getCodigo())) {
                throw new BusinessException("Você não possui permissão para excluir visitantes.");
            }
        } else {
            if (!permissoes.contains(WebPermissao.PEDESTRE_EXCLUIR.getCodigo())) {
                throw new BusinessException("Você não possui permissão para excluir pedestres.");
            }
        }

        pedestreExistente.setStatus(Status.INATIVO);
        pedestreExistente.setDataRemovido(LocalDateTime.now());
        pedestreExistente.setRemovido(true);
        pedestreExistente.setCodigoCartaoAcesso(null);

        Pedestre salvo = pedestreGateway.save(pedestreExistente);

        // Como o legado (ConsultaPedestreController.excluirPedestre): avisa as estações na hora,
        // para a pessoa deixar de passar e a face sair das câmeras sem esperar o sincronismo periódico.
        desktopSyncGateway.notificarCadastroMelhorEsforco(salvo, clienteTemFacial(idClienteLogado), false);
        log.info("Pedestre/Visitante id={} tipo={} excluído com sucesso (exclusão lógica).",
                idPedestre, pedestreExistente.getTipo());
    }

    private boolean clienteTemFacial(Long idCliente) {
        List<Parametro> parametros = parametroGateway.findAllByCliente(idCliente);
        if (parametros != null) {
            for (Parametro p : parametros) {
                if (p != null && p.getNome() != null
                        && ParametroCatalogo.ENVIO_FACIAL.getNomePersistido()
                        .equals(ParametroCatalogo.normalizarNomeLegado(p.getNome()))) {
                    return Boolean.TRUE.equals(ParametroCatalogo.ENVIO_FACIAL.converterPersistidoParaTipado(p.getValor()));
                }
            }
        }
        return Boolean.TRUE.equals(ParametroCatalogo.ENVIO_FACIAL.converterPersistidoParaTipado(
                ParametroCatalogo.ENVIO_FACIAL.getValorPadraoPersistido()));
    }
}

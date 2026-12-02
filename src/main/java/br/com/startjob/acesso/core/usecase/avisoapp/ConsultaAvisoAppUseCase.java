package br.com.startjob.acesso.core.usecase.avisoapp;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.Set;

@RequiredArgsConstructor
@Component
public class ConsultaAvisoAppUseCase {

    private final AvisoAppGateway avisoAppGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public Page<AvisoAppResumo> execute(String busca, Pageable pageable) {
        Usuario loggedUser = obterUsuarioLogadoComPermissao();
        String buscaNormalizada = trimToNull(busca);

        return avisoAppGateway.buscarAvisos(
                loggedUser.getCliente().getId(),
                buscaNormalizada,
                pageable
        );
    }

    public AvisoApp buscarPorId(Long id) {
        if (id == null) {
            throw new BusinessException("Identificador do aviso não informado.");
        }

        Usuario loggedUser = obterUsuarioLogadoComPermissao();

        AvisoApp aviso = avisoAppGateway.findById(id)
                .orElseThrow(() -> new BusinessException("Aviso não encontrado."));

        if (Boolean.TRUE.equals(aviso.getRemovido())) {
            throw new BusinessException("Aviso não encontrado.");
        }

        if (aviso.getCliente() == null
                || !aviso.getCliente().getId().equals(loggedUser.getCliente().getId())) {
            throw new BusinessException("O aviso não pertence ao seu cliente.");
        }

        return aviso;
    }

    private Usuario obterUsuarioLogadoComPermissao() {
        Usuario loggedUser = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(loggedUser);
        if (!permissoes.contains(WebPermissao.AVISO_APP_VER.getCodigo())
                && !permissoes.contains(WebPermissao.AVISO_APP_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para consultar avisos do app.");
        }

        if (loggedUser.getCliente() == null || loggedUser.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        return loggedUser;
    }

    private String trimToNull(String valor) {
        if (valor == null) {
            return null;
        }
        String trimmed = valor.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

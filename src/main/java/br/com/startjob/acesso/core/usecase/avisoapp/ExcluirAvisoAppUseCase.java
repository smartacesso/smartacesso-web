package br.com.startjob.acesso.core.usecase.avisoapp;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Component
public class ExcluirAvisoAppUseCase {

    private final AvisoAppGateway avisoAppGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    @Transactional
    public void execute(Long idAviso) {
        if (idAviso == null) {
            throw new BusinessException("Identificador do aviso não informado.");
        }

        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.AVISO_APP_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para excluir avisos do app.");
        }

        AvisoApp avisoExistente = avisoAppGateway.findById(idAviso)
                .orElseThrow(() -> new BusinessException("Aviso não encontrado."));

        if (Boolean.TRUE.equals(avisoExistente.getRemovido())) {
            throw new BusinessException("Aviso não encontrado.");
        }

        Long idClienteLogado = usuarioLogado.getCliente() != null ? usuarioLogado.getCliente().getId() : null;
        if (avisoExistente.getCliente() == null
                || !avisoExistente.getCliente().getId().equals(idClienteLogado)) {
            throw new BusinessException("O aviso não pertence ao seu cliente.");
        }

        avisoExistente.setRemovido(true);
        avisoExistente.setDataRemovido(LocalDateTime.now());

        avisoAppGateway.save(avisoExistente);
        log.info("Aviso do app id={} excluído com sucesso (exclusão lógica).", idAviso);
    }
}

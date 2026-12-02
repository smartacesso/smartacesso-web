package br.com.startjob.acesso.core.usecase.avisoapp;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Component
public class SalvarAvisoAppUseCase {

    public static final int MAX_TITULO_LENGTH = 255;
    public static final int MAX_DESCRICAO_LENGTH = 2000;
    public static final int MAX_IMAGEM_BYTES = 3_145_728; // 3 MB

    private final AvisoAppGateway avisoAppGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final AppPushNotificationUseCase appPushNotificationUseCase;

    public AvisoApp execute(AvisoApp avisoApp) {
        return execute(avisoApp, false);
    }

    public AvisoApp execute(AvisoApp avisoApp, boolean removerImagem) {
        if (avisoApp == null) {
            throw new BusinessException("Dados do aviso não informados.");
        }

        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.AVISO_APP_EDITAR.getCodigo())) {
            throw new BusinessException("Você não possui permissão para salvar avisos do app.");
        }

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Long idClienteLogado = usuarioLogado.getCliente().getId();

        validarENormalizarCampos(avisoApp);

        if (!removerImagem && avisoApp.possuiImagem()) {
            validarImagem(avisoApp.getImagem());
        }

        boolean novoRegistro = (avisoApp.getId() == null);
        if (novoRegistro) {
            avisoApp.setCliente(usuarioLogado.getCliente());
            avisoApp.setRemovido(false);
            if (avisoApp.getDataPublicacao() == null) {
                avisoApp.setDataPublicacao(LocalDateTime.now());
            }
            tratarImagem(avisoApp, null, removerImagem);
        } else {
            AvisoApp existente = avisoAppGateway.findById(avisoApp.getId())
                    .orElseThrow(() -> new BusinessException("Aviso não encontrado."));

            if (Boolean.TRUE.equals(existente.getRemovido())) {
                throw new BusinessException("Aviso não encontrado.");
            }

            if (existente.getCliente() == null || !existente.getCliente().getId().equals(idClienteLogado)) {
                throw new BusinessException("O aviso não pertence ao seu cliente.");
            }

            avisoApp.setCliente(existente.getCliente());
            avisoApp.setDataCriacao(existente.getDataCriacao());
            avisoApp.setRemovido(false);
            if (avisoApp.getDataPublicacao() == null) {
                avisoApp.setDataPublicacao(
                        existente.getDataPublicacao() != null ? existente.getDataPublicacao() : LocalDateTime.now()
                );
            }
            tratarImagem(avisoApp, existente, removerImagem);
        }

        AvisoApp salvo = avisoAppGateway.save(avisoApp);
        log.info("Aviso do app id={} salvo com sucesso (novo={}).", salvo.getId(), novoRegistro);

        appPushNotificationUseCase.notificarAviso(salvo, novoRegistro);

        return salvo;
    }

    private void validarENormalizarCampos(AvisoApp avisoApp) {
        if (avisoApp.getTitulo() == null || avisoApp.getTitulo().isBlank()) {
            throw new BusinessException("Título é obrigatório.");
        }
        String tituloNormalizado = avisoApp.getTitulo().trim();
        if (tituloNormalizado.length() > MAX_TITULO_LENGTH) {
            throw new BusinessException("Título deve ter no máximo 255 caracteres.");
        }
        avisoApp.setTitulo(tituloNormalizado);

        String descricaoNormalizada = trimOrNull(avisoApp.getDescricao());
        if (descricaoNormalizada != null && descricaoNormalizada.length() > MAX_DESCRICAO_LENGTH) {
            throw new BusinessException("Descrição deve ter no máximo 2000 caracteres.");
        }
        avisoApp.setDescricao(descricaoNormalizada);
    }

    private void validarImagem(byte[] imagem) {
        if (imagem.length > MAX_IMAGEM_BYTES) {
            throw new BusinessException("A imagem deve ter no máximo 3 MB.");
        }
        if (!AvisoApp.isImagemPermitida(imagem)) {
            throw new BusinessException("Formato de imagem inválido. Utilize apenas JPG ou PNG.");
        }
    }

    private void tratarImagem(AvisoApp avisoApp, AvisoApp existente, boolean removerImagem) {
        if (removerImagem) {
            avisoApp.setImagem(null);
            return;
        }
        if (avisoApp.possuiImagem()) {
            return;
        }
        if (existente != null) {
            avisoApp.setImagem(existente.getImagem());
        } else {
            avisoApp.setImagem(null);
        }
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

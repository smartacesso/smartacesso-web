package br.com.startjob.acesso.core.usecase.local;

import br.com.startjob.acesso.core.domain.local.Local;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.LocalGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Cadastro de locais, como o CadastroLocalController do legado: nome obrigatório, UUID gerado na
 * criação e lista de câmeras. Ao salvar ou excluir, as estações conectadas são chamadas a sincronizar.
 */
@Component
@RequiredArgsConstructor
public class LocaisUseCase {

    static final int MAX_NOME = 255;

    private final LocalGateway locais;
    private final DesktopSyncGateway desktopSync;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public List<Local> listar(String nome) {
        return locais.listar(cliente(WebPermissao.LOCAL_VER), nome);
    }

    public Local salvar(Long id, String nome, List<String> cameras) {
        Long cliente = cliente(WebPermissao.LOCAL_EDITAR);
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty()) {
            throw new BusinessException("Informe o nome do local.");
        }
        if (n.length() > MAX_NOME) {
            throw new BusinessException("O nome do local pode ter no máximo " + MAX_NOME + " caracteres.");
        }
        if (id != null && locais.buscar(cliente, id).isEmpty()) {
            throw new BusinessException("Local não encontrado.");
        }
        if (locais.existeNome(cliente, n, id)) {
            throw new BusinessException("Já existe um local com o nome \"" + n + "\".");
        }
        List<String> limpas = cameras == null ? List.of() : List.copyOf(new LinkedHashSet<>(cameras.stream()
                .filter(Objects::nonNull).map(String::trim).filter(c -> !c.isEmpty()).toList()));
        Local salvo = locais.salvar(cliente, id, n, limpas);
        desktopSync.notificarSyncImediato(cliente);
        return salvo;
    }

    public void excluir(Long id) {
        Long cliente = cliente(WebPermissao.LOCAL_EDITAR);
        if (locais.buscar(cliente, id).isEmpty()) {
            throw new BusinessException("Local não encontrado.");
        }
        locais.excluir(cliente, id);
        desktopSync.notificarSyncImediato(cliente);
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

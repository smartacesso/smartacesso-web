package br.com.startjob.acesso.core.usecase.estacao;

import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.domain.estacao.AtualizacaoEstacao;
import br.com.startjob.acesso.core.domain.estacao.VersaoPacote;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AtualizacaoEstacaoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Atualização automática da estação. O técnico publica o instalador (desktop, Core e TopData) na web; o Core de
 * cada estação consulta de tempos em tempos, baixa, confere o SHA-256 e instala na janela de horário dela. O botão
 * "Atualizar agora" manda o comando pelo canal de comandos e a estação instala na hora, sem esperar a consulta.
 */
@Component
@RequiredArgsConstructor
public class AtualizacaoEstacaoUseCase {

    private final AtualizacaoEstacaoGateway gateway;
    private final DesktopSyncGateway desktopSync;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public Optional<AtualizacaoEstacao> consultar() {
        return gateway.buscar(usuario(WebPermissao.ESTACAO_VER).getCliente().getId());
    }

    public AtualizacaoEstacao publicar(String versao, String nomeArquivo, InputStream conteudo,
                                       AtualizacaoEstacao.Alcance alcance, List<Long> estacoes, boolean reverter) {
        Usuario u = usuario(WebPermissao.ESTACAO_EDITAR);
        if (!VersaoPacote.valida(versao)) {
            throw new BusinessException("Versão inválida. Use números separados por ponto, como 1.0.40.");
        }
        if (nomeArquivo == null || !nomeArquivo.toLowerCase().endsWith(".exe")) {
            throw new BusinessException("Envie o instalador da estação (SmartAcesso-Setup-x.y.z.exe).");
        }
        AtualizacaoEstacao.Alcance a = alcance == null ? AtualizacaoEstacao.Alcance.TODAS : alcance;
        if (a == AtualizacaoEstacao.Alcance.SELECIONADAS && (estacoes == null || estacoes.isEmpty())) {
            throw new BusinessException("Escolha ao menos uma estação para o piloto.");
        }
        return gateway.publicar(u.getCliente().getId(), versao, conteudo, a,
                estacoes == null ? List.of() : estacoes, reverter, u.getLogin());
    }

    public void remover() {
        gateway.remover(usuario(WebPermissao.ESTACAO_EDITAR).getCliente().getId());
    }

    /** Manda a estação baixar e instalar agora a versão publicada. */
    public ResultadoComandoDesktop atualizarAgora(Long estacaoId) {
        Long cliente = usuario(WebPermissao.ESTACAO_EDITAR).getCliente().getId();
        AtualizacaoEstacao a = gateway.buscar(cliente)
                .orElseThrow(() -> new BusinessException("Nenhuma atualização publicada para as estações."));
        if (!a.valePara(estacaoId)) {
            throw new BusinessException("A atualização publicada não vale para esta estação (piloto).");
        }
        return desktopSync.enviarComandoEstacao(cliente, estacaoId, ComandoDesktop.builder()
                .action(ComandoDesktop.ATUALIZAR_ESTACAO)
                .identifier(a.versao())
                .build());
    }

    /** Para a estação: a versão publicada, se vale para ela e é mais nova que a instalada. */
    public Optional<AtualizacaoEstacao> paraEstacao(Long clienteId, Long estacaoId, String versaoInstalada) {
        return gateway.buscar(clienteId)
                .filter(a -> a.valePara(estacaoId))
                .filter(a -> a.deveInstalar(versaoInstalada));
    }

    /** Arquivo para a estação baixar; só se a publicação vale para ela. */
    public Optional<Path> arquivoParaEstacao(Long clienteId, Long estacaoId) {
        return gateway.buscar(clienteId).filter(a -> a.valePara(estacaoId)).flatMap(a -> gateway.arquivo(clienteId));
    }

    private Usuario usuario(WebPermissao permissao) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(permissao.getCodigo())) {
            throw new BusinessException("Você não possui permissão para esta ação.");
        }
        return usuario;
    }
}

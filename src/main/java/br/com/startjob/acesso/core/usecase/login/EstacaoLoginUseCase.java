package br.com.startjob.acesso.core.usecase.login;

import br.com.startjob.acesso.core.domain.login.EstacaoAutenticada;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.exception.LoginBusinessException;
import br.com.startjob.acesso.core.gateway.ClienteGateway;
import br.com.startjob.acesso.core.gateway.EstacaoLoginGateway;
import br.com.startjob.acesso.core.gateway.PlanoGateway;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Login da máquina da estação (LoginEJB.validaEstacao do legado) e a renovação sem senha
 * (LoginApiService.refreshStation). Qualquer falha vira "não autorizado", sem dizer o motivo.
 */
@Component
@RequiredArgsConstructor
public class EstacaoLoginUseCase {

    static final String NAO_AUTORIZADO = "msgs.account.usuario.nao.autorizado";

    private final EstacaoLoginGateway estacoes;
    private final ClienteGateway clienteGateway;
    private final PlanoGateway planoGateway;
    private final PasswordHasher passwordHasher;

    @Transactional
    public EstacaoAutenticada entrar(String unidade, String login, String senha) {
        if (unidade == null || login == null || senha == null || clienteGateway.countByUnidadeAtiva(unidade) <= 0) {
            throw new LoginBusinessException(NAO_AUTORIZADO);
        }
        List<EstacaoAutenticada> achadas = estacoes.porLoginEUnidade(login, unidade);
        if (achadas.size() != 1) {
            throw new LoginBusinessException(NAO_AUTORIZADO);
        }
        EstacaoAutenticada e = achadas.getFirst();
        if (!passwordHasher.matches(senha, e.senha())) {
            throw new LoginBusinessException(NAO_AUTORIZADO);
        }
        // Mesmo upgrade do legado (EncryptionUtils.needsRehash): estação passa a PBKDF2 no primeiro login.
        if (!PasswordHasher.isPbkdf2(e.senha())) {
            estacoes.trocarHashSenha(e.id(), passwordHasher.hash(senha));
        }
        if (Status.INATIVO.equals(e.status())) {
            throw new LoginBusinessException("msgs.account.usuario.nao.encontrado");
        }
        exigirPlano(e.clienteId());
        return e;
    }

    /** Estação do sub do token, se for do mesmo cliente, ativa e não removida. Vazio: o sub não é estação. */
    @Transactional(readOnly = true)
    public Optional<EstacaoAutenticada> renovar(Long subjectId, Long clienteId) {
        Optional<EstacaoAutenticada> achada = estacoes.porId(subjectId);
        achada.ifPresent(e -> {
            if (e.clienteId() == null || !e.clienteId().equals(clienteId) || e.removida()
                    || Status.INATIVO.equals(e.status())) {
                throw new LoginBusinessException(NAO_AUTORIZADO);
            }
        });
        return achada;
    }

    private void exigirPlano(Long clienteId) {
        if (clienteId == null) {
            throw new LoginBusinessException(NAO_AUTORIZADO);
        }
        var planos = planoGateway.findAtivos(clienteId, LocalDateTime.now(), PageRequest.of(0, 1));
        if (planos == null || planos.isEmpty()) {
            throw new LoginBusinessException("msgs.account.usuario.nenhum.plano.ativo");
        }
    }
}

package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.login.EstacaoAutenticada;

import java.util.List;
import java.util.Optional;

public interface EstacaoLoginGateway {

    /** Estações não removidas com o login exato na unidade (unidade sem diferenciar maiúsculas). */
    List<EstacaoAutenticada> porLoginEUnidade(String login, String unidade);

    Optional<EstacaoAutenticada> porId(Long id);

    void trocarHashSenha(Long id, String hash);
}

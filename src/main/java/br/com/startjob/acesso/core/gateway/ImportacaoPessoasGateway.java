package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.importacao.LinhaImportacao;

import java.util.Optional;

/** Consultas e gravação da importação de pessoas, sempre dentro do cliente. */
public interface ImportacaoPessoasGateway {

    Optional<Long> porCpf(Long idCliente, String cpf);

    Optional<Long> porMatricula(Long idCliente, String matricula);

    Optional<Long> empresaPorNome(Long idCliente, String nome);

    /** Pessoa ativa do cliente com o cartão (sem zeros à esquerda). */
    Optional<Long> donoDoCartao(Long idCliente, String cartao);

    /** Cria ou atualiza (idPessoa da linha); departamento e cargo pelo nome, criados na empresa se faltarem. */
    Long gravar(Long idCliente, LinhaImportacao linha);
}

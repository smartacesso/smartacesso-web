package br.com.startjob.acesso.core.domain.responsavel;

import br.com.startjob.acesso.core.enumeration.Status;

import java.time.LocalDate;

/**
 * Responsável (TB_RESPONSIBLE) como aparece no cadastro. A senha nunca sai daqui.
 *
 * @param dependentes pessoas ativas ligadas ao responsável (pedestre_responsible_entity)
 */
public record ResponsavelCadastro(Long id, String nome, String email, String cpf, String rg, String celular,
                                  LocalDate dataNascimento, String descricao, Status status, String login,
                                  boolean temSenha, long dependentes) {
}

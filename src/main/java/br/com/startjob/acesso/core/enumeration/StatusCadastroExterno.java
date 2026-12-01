package br.com.startjob.acesso.core.enumeration;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum StatusCadastroExterno {

    AGUARDANDO_CADASTRO("Aguardando cadastro"),
    CADASTRADO("Cadastro em validação"),
    PROCESSADO("Processado"),
    ERRO("Erro"),
    AGUARDANDO_APROVACAO("Aguardando aprovação"),
    APROVADO("Aprovado"),
    RECUSADO("Recusado");

    private final String descricao;
}

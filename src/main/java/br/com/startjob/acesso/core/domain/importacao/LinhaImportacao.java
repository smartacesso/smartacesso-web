package br.com.startjob.acesso.core.domain.importacao;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.util.ArrayList;
import java.util.List;

/**
 * Uma linha da planilha de pessoas, já normalizada e validada.
 *
 * @param numero  linha na planilha (o cabeçalho é a 1)
 * @param acao    CRIAR, ATUALIZAR ou ERRO
 * @param idPessoa cadastro que será atualizado (achado por CPF, depois matrícula)
 */
public record LinhaImportacao(int numero, String nome, String cpf, String matricula, String cartao, String email,
                              String celular, String telefone, String empresa, Long idEmpresa, String departamento,
                              String cargo, TipoPedestre tipo, String observacao, String acao, Long idPessoa,
                              List<String> erros) {

    public LinhaImportacao {
        erros = erros == null ? new ArrayList<>() : erros;
    }

    public boolean valida() {
        return erros.isEmpty();
    }
}

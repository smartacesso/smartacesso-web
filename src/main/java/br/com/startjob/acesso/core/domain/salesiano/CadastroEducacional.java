package br.com.startjob.acesso.core.domain.salesiano;

/** Uma linha da sentença RDC.API.002 do TOTVS RM Educacional (aluno, funcionário ou responsável). */
public record CadastroEducacional(
        int codColigada,
        int codFilial,
        String origem,
        String nomeColigada,
        String cnpjFilial,
        String nomeFilial,
        String nome,
        String genero,
        String matricula,
        String codTurma,
        String curso,
        String cpf,
        String codStatus
) {
}

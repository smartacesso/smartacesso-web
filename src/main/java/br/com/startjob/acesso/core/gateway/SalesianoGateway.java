package br.com.startjob.acesso.core.gateway;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

/** Persistência da integração Salesiano (TOTVS RM Educacional). */
public interface SalesianoGateway {

    /** Data da última importação (TB_INTEGRACAO_SALESIANO); vazio na primeira vez. */
    Optional<LocalDateTime> ultimaImportacao();

    void gravarUltimaImportacao(LocalDateTime quando);

    /** Cliente da coligada/filial TOTVS, se já existir. */
    Optional<Long> cliente(String codColigada, String codFilial);

    /** Cria cliente, plano de 5 anos e usuário "admin" (senha aleatória), como o legado. */
    Long criarCliente(NovoCliente novo);

    /** Cria ou atualiza a pessoa (procurada por nome + CPF no cliente). */
    void salvarPessoa(Long idCliente, Pessoa pessoa);

    /** Põe o responsável (pelo CPF) entre os responsáveis dos alunos com estas matrículas. */
    void vincularResponsavel(Long idCliente, String cpfResponsavel, Set<String> matriculasAlunos);

    record NovoCliente(String nome, String cnpj, String codColigada, String codFilial, String unidade,
                       String nomePlano) {
    }

    /**
     * Dados calculados pelas regras. {@code codigoCartao} só vale para quem é novo; {@code credenciaisApp} dá
     * login e senha = CPF ao responsável que ainda não tem login (se nenhum outro usa esse login).
     */
    record Pessoa(String nome, String cpf, String genero, boolean ativo, String matricula,
                  String matriculaReferencia, String codigoCartao, String empresa, String departamento,
                  String cargo, String centroCusto, boolean credenciaisApp) {
    }
}

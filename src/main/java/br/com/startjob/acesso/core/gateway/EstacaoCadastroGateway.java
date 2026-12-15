package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.estacao.EstacaoCadastro;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface EstacaoCadastroGateway {

    List<EstacaoCadastro> listar(Long idCliente, String busca);

    Optional<EstacaoCadastro> buscar(Long idCliente, Long id);

    /** Outra estação ativa do cliente ou usuário web do cliente com o mesmo login. */
    boolean loginEmUso(Long idCliente, String login, Long excetoId);

    /**
     * Cria ou altera. {@code senhaCifrada} e {@code senhaHikivision} nulas mantêm as atuais.
     * {@code principalDaUnidade} grava ou limpa TB_CLIENTE.ID_ESTACAO_PRINCIPAL.
     */
    EstacaoCadastro salvar(Long idCliente, EstacaoCadastro dados, String senhaCifrada, String senhaHikivision);

    /** Exclusão lógica; deixa de ser a principal se era. */
    void excluir(Long idCliente, Long id);

    /**
     * Backup de equipamentos que o Core da estação enviou (saveBackupByUser): o JSON como chegou e quando a
     * configuração da estação foi gravada pela última vez. Vazio se a estação não existe.
     */
    Optional<BackupEquipamentos> backupEquipamentos(Long idCliente, Long id);

    /**
     * Nome que cada equipamento tem nas estações do cliente, pelo backup que o Core envia: o código que vai
     * gravado no acesso (identifier, ex. "TopData Catraca 1 3570") e o nome dado na estação ("LINEA ENTRADA").
     * Quando duas estações divergem vale a configuração gravada por último. Equipamento sem nome próprio entra
     * com o próprio código.
     */
    Map<String, String> nomesDeEquipamento(Long idCliente);

    record BackupEquipamentos(String nomeEstacao, String json, java.time.LocalDateTime gravadoEm) {
    }
}

package br.com.startjob.acesso.core.domain.estacao;

/**
 * Backup de preferências e equipamentos do desktop (TB_CONFIGURACAO_DESKTOP.BACKUP_PREFERENCES e
 * BACKUP_DEVICES, JSON que a estação monta). Não substitui backup de disco nem do MySQL.
 */
public final class BackupEstacao {

    private BackupEstacao() {
    }

    /** Item de backupDevices (DeviceTO do legado) que vira linha de TB_EQUIPAMENTO. */
    public record Dispositivo(String identificador, String fabricante, String nome, String local) {
    }

    /**
     * Resultado da gravação. {@code idUsuario} só vem quando quem gravou foi um usuário (login de usuário na
     * estação): nesse caso o legado também espelha os equipamentos do backup em TB_EQUIPAMENTO.
     */
    public record Gravado(Long idUsuario, String dispositivosGravados) {
    }
}

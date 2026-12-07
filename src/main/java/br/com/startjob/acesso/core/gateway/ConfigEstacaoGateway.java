package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.estacao.BackupEstacao;
import br.com.startjob.acesso.core.domain.estacao.ConfigEstacao;

import java.util.List;
import java.util.Optional;

public interface ConfigEstacaoGateway {

    /**
     * Configuração da estação {@code id} ou, se não houver estação com esse id, do usuário (login de usuário
     * na estação). Vazio quando nenhum dos dois existe no cliente.
     */
    Optional<ConfigEstacao> buscar(Long idCliente, Long id);

    /** Altera a configuração da estação, criando se não houver. Vazio quando a estação não existe no cliente. */
    Optional<ConfigEstacao> alterar(Long idCliente, Long idEstacao, ConfigEstacao.Alteracao alteracao);

    /**
     * Grava o backup na configuração da estação ou, se não houver estação com esse id, do usuário. Texto vazio
     * não apaga o gravado. Vazio quando nenhum dos dois existe no cliente.
     */
    Optional<BackupEstacao.Gravado> salvarBackup(Long idCliente, Long id, String preferencias, String dispositivos);

    /**
     * Espelha os dispositivos do backup nos equipamentos do usuário: atualiza pelo identificador, cria os
     * novos e marca como removidos os que saíram da lista.
     */
    void sincronizarEquipamentos(Long idCliente, Long idUsuario, List<BackupEstacao.Dispositivo> dispositivos);
}

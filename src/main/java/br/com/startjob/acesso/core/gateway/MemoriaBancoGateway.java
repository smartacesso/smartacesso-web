package br.com.startjob.acesso.core.gateway;

import java.util.OptionalLong;

/** Memória que o banco usa para manter tabelas e índices em RAM. Só o MySQL informa (innodb_buffer_pool_size). */
public interface MemoriaBancoGateway {

    /** Bytes do buffer pool do MySQL; vazio em outro banco ou se não deu para ler. */
    OptionalLong bufferPoolBytes();
}

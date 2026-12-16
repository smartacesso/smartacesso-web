package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.estacao.AtualizacaoEstacao;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Instalador da estação publicado por cliente. Guarda o arquivo e os dados dele, sem banco. */
public interface AtualizacaoEstacaoGateway {

    Optional<AtualizacaoEstacao> buscar(Long clienteId);

    /** Grava o instalador (calcula SHA-256 e tamanho) e passa a valer no lugar do anterior. */
    AtualizacaoEstacao publicar(Long clienteId, String versao, InputStream conteudo, AtualizacaoEstacao.Alcance alcance,
                                List<Long> estacoes, boolean reverter, String publicadoPor);

    void remover(Long clienteId);

    /** Regrava só os dados da publicação (alcance, estações, voltar versão); o instalador fica o mesmo. */
    AtualizacaoEstacao salvarDados(Long clienteId, AtualizacaoEstacao dados);

    /** Arquivo do instalador publicado, se houver. */
    Optional<Path> arquivo(Long clienteId);
}

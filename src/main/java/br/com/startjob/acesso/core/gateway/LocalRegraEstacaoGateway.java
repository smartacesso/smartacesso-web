package br.com.startjob.acesso.core.gateway;

import java.util.List;

/** Locais e regras que a estação sobe (uploadLocais/uploadRegras do legado), sempre no cliente do token. */
public interface LocalRegraEstacaoGateway {

    /**
     * Grava o local pelo UUID da estação ou, se a web ainda não o tem, pelo nome de um local sem UUID; senão
     * cria. {@code removido} null não mexe; {@code cameras} null não mexe na lista de câmeras Hikvision.
     */
    void gravarLocal(Long idCliente, String uuid, String nome, Boolean removido, List<String> cameras);

    /**
     * Atualiza plano e template de uma regra do cliente, achada pelo unique id ou pelo id. Regra que a web não
     * conhece é ignorada. Unique id só é gravado se a regra ainda não tiver.
     */
    void atualizarRegra(Long idCliente, Long id, String uniqueId, Integer idPlano, Integer idTemplate);
}

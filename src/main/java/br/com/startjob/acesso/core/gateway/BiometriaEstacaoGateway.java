package br.com.startjob.acesso.core.gateway;

/**
 * Digitais que a estação cadastra ou apaga (saveBiometry/deleteOneBiometry do legado). Toda alteração muda
 * o DATA_ALTERACAO do pedestre, para a digital descer às outras estações no próximo sincronismo.
 */
public interface BiometriaEstacaoGateway {

    /**
     * Pedestre do cliente pelo unique id ou, sem ele, pelo id. Ids da estação a partir de 10^12 são
     * provisórios (relógio em ms) e não existem na web. Null se não achar.
     */
    Long localizarPedestre(Long idCliente, String uniqueId, Long id);

    /** Grava a digital. Mesma digital (template igual) do mesmo pedestre não duplica. */
    void gravar(Long idPedestre, String dedo, byte[] template, byte[] sample);

    /** Apaga as digitais do pedestre com esse template. False se o pedestre não é do cliente. */
    boolean apagar(Long idCliente, Long idPedestre, byte[] template);
}

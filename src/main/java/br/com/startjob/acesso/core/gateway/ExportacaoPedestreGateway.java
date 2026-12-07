package br.com.startjob.acesso.core.gateway;

import java.util.List;

/** Leitura para as exportações de pedestres do desktop (planilha e fotos), sempre dentro do cliente. */
public interface ExportacaoPedestreGateway {

    record PedestreExportado(Long id, String nome, String cpf, String matricula, String empresa, String tipo,
                             boolean sempreLiberado) {
    }

    record FotoPedestre(Long id, String nome, byte[] foto) {
    }

    /** Os pedestres escolhidos do cliente; sem ids, os pedestres (não visitantes) ativos, por nome, até o limite. */
    List<PedestreExportado> pedestres(Long idCliente, List<Long> ids, int limite);

    /** Fotos dos pedestres escolhidos do cliente que têm foto, na ordem dos ids. */
    List<FotoPedestre> fotos(Long idCliente, List<Long> ids);
}

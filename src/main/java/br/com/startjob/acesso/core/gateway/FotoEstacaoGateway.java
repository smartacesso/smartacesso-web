package br.com.startjob.acesso.core.gateway;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Fotos dos pedestres para a estação (PhotoService do legado), sempre do cliente do token. */
public interface FotoEstacaoGateway {

    /** Pedestres com foto alterada depois de {@code desde} (ou criados depois, se a foto nunca mudou). */
    List<Long> idsComFotoAlterada(Long idCliente, LocalDateTime desde);

    /** Foto de cada id do cliente, na ordem do id. Pedestre sem foto vem com null. */
    Map<Long, byte[]> fotos(Long idCliente, List<Long> ids);
}

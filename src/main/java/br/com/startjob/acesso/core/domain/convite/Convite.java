package br.com.startjob.acesso.core.domain.convite;

import java.time.LocalDateTime;

/**
 * Visitante convidado com período marcado (TB_PEDESTRE, justificativa "Convite").
 *
 * @param qrCode      QR estático de acesso, no modo QR
 * @param linkFacial  link do pré-cadastro facial (página pública do legado), no modo FACE
 */
public record Convite(Long id, String nome, String documento, Long idEmpresa, String empresa,
                      LocalDateTime inicio, LocalDateTime fim, String qrCode, String linkFacial) {
}

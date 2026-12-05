package br.com.startjob.acesso.core.domain.cliente;

import br.com.startjob.acesso.core.enumeration.Status;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Cliente (unidade) como a gestão da plataforma vê. {@code loginAdministrador} é o primeiro usuário
 * ADMINISTRADOR da unidade, quando houver.
 */
public record ClienteAdmin(Long id, String nome, String unidade, String cnpj, String email, String telefone,
                           String celular, String contato, Status status, List<Plano> planos,
                           String loginAdministrador, long pessoas) {

    /** Plano de cobrança (TB_PLANO). {@code valor} é float no legado. */
    public record Plano(Long id, String nome, Status status, LocalDateTime inicio, LocalDateTime fim,
                        String periodicidade, Long diaVencimento, Double valor) {
    }
}

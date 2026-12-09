package br.com.startjob.acesso.core.usecase.app;

import br.com.startjob.acesso.core.domain.app.ConsultasApp.AcessoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.AvisoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.EncomendaApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.Pagina;
import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.gateway.ConsultaAppGateway;
import br.com.startjob.acesso.core.usecase.email.NotificacaoEmailUseCase;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Listas do app (acessos, resumo, encomendas e avisos) com a regra de perfil do AppRequestService do legado:
 * COMUM vê só a si; RESPONSAVEL também os tutorados; GERENCIAL também a empresa e todas as encomendas do cliente.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsultasAppUseCase {

    private final ConsultaAppGateway consultas;
    private final AppPushNotificationUseCase push;
    private final NotificacaoEmailUseCase emails;

    public record Resumo(long acessosHoje, long encomendasPendentes) {
    }

    public Pagina<AcessoApp> acessos(Long pedestreId, Long idCliente, String perfil, String dataInicio,
                                     String dataFim, String sentido, String busca, int pagina, int tamanho) {
        LocalDateTime inicio = inicio(dataInicio);
        LocalDateTime fim = fim(dataFim, true);
        return consultas.acessos(idsPermitidos(pedestreId, perfil), idCliente, inicio, fim, sentido, busca, pagina,
                tamanho);
    }

    public Resumo resumo(Long pedestreId, Long idCliente, String perfil) {
        LocalDateTime hoje = LocalDate.now().atStartOfDay();
        long acessos = consultas.contarAcessos(idsPermitidos(pedestreId, perfil), idCliente, hoje, hoje.plusDays(1));
        long encomendas = consultas.contarEncomendasPendentes(pedestreId, idCliente, gerencial(perfil));
        return new Resumo(acessos, encomendas);
    }

    public Pagina<EncomendaApp> encomendas(Long pedestreId, Long idCliente, String perfil, String dataInicio,
                                           String dataFim, String status, String busca, int pagina, int tamanho) {
        return consultas.encomendas(pedestreId, idCliente, inicio(dataInicio), fim(dataFim, false), status, busca,
                pagina, tamanho, gerencial(perfil));
    }

    /** Só o destinatário ou a gestão; avisa o destinatário por push. */
    public EncomendaApp confirmarRetirada(Long pedestreId, Long idCliente, String perfil, Long id, String nome,
                                          String documento) {
        if (id == null) {
            throw AppApiException.invalido("id é obrigatório", "INVALID_PARAMS");
        }
        if (nome == null || nome.isBlank() || documento == null || documento.isBlank()) {
            throw AppApiException.invalido("nomeQuemRetirou e documentoQuemRetirou são obrigatórios", "INVALID_PARAMS");
        }
        EncomendaApp e = consultas.encomenda(id, idCliente)
                .orElseThrow(() -> AppApiException.naoEncontrado("Encomenda não encontrada"));
        if (!gerencial(perfil) && !pedestreId.equals(e.destinatarioId())) {
            throw new AppApiException(403, "Você não tem permissão para confirmar a retirada desta encomenda",
                    "FORBIDDEN");
        }
        if ("S".equals(e.confirmaRetirada())) {
            throw AppApiException.invalido("Encomenda já foi retirada", "ALREADY_CONFIRMED");
        }
        EncomendaApp salva = consultas.registrarRetirada(id, nome.trim(), documento.trim(), LocalDateTime.now());
        avisarRetirada(salva);
        emails.correspondenciaRetirada(salva.id());
        return salva;
    }

    public Pagina<AvisoApp> avisos(Long idCliente, String busca, int pagina, int tamanho) {
        return consultas.avisos(idCliente, busca, pagina, tamanho);
    }

    public byte[] imagemAviso(Long idCliente, Long id) {
        return consultas.imagemAviso(id, idCliente).orElse(null);
    }

    public static boolean podeConfirmarRetirada(EncomendaApp e, Long pedestreId, String perfil) {
        if (e == null || "S".equals(e.confirmaRetirada())) {
            return false;
        }
        return gerencial(perfil) || (pedestreId != null && pedestreId.equals(e.destinatarioId()));
    }

    private List<Long> idsPermitidos(Long pedestreId, String perfil) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(pedestreId);
        if ("RESPONSAVEL".equals(perfil)) {
            ids.addAll(consultas.idsTutorados(pedestreId));
        } else if ("GERENCIAL".equals(perfil)) {
            ids.addAll(consultas.idsFuncionarios(pedestreId));
        }
        return new ArrayList<>(ids);
    }

    private static boolean gerencial(String perfil) {
        return "GERENCIAL".equals(perfil);
    }

    private static LocalDateTime inicio(String v) {
        return v == null || v.isEmpty() ? null : dia(v).atStartOfDay();
    }

    /** Fim do dia informado; sem data, agora (acessos) ou sem limite (encomendas), como o legado. */
    private static LocalDateTime fim(String v, boolean agoraSeVazio) {
        if (v == null || v.isEmpty()) {
            return agoraSeVazio ? LocalDateTime.now() : null;
        }
        return dia(v).atTime(LocalTime.of(23, 59, 59, 999_000_000));
    }

    private static LocalDate dia(String v) {
        try {
            return LocalDate.parse(v.trim().length() > 10 ? v.trim().substring(0, 10) : v.trim());
        } catch (DateTimeParseException e) {
            throw AppApiException.invalido("Data inválida: " + v, "INVALID_PARAMS");
        }
    }

    private void avisarRetirada(EncomendaApp e) {
        if (e.destinatarioId() == null) {
            return;
        }
        try {
            String titulo = "Retirada confirmada";
            String corpo = e.nomeQuemRetirou() != null && !e.nomeQuemRetirou().isBlank()
                    ? "Retirada por " + e.nomeQuemRetirou().trim()
                    : "Sua encomenda foi retirada na portaria";
            Map<String, String> dados = AppPushNotificationUseCase.montarPayload("retirada_encomenda", "/entregas",
                    e.id(), titulo, corpo);
            push.enviarParaPedestres(List.of(e.destinatarioId()), titulo, corpo, dados);
        } catch (RuntimeException ex) {
            log.warn("Falha ao enviar push de retirada de encomenda id={}", e.id(), ex);
        }
    }
}

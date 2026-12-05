package br.com.startjob.acesso.core.usecase.permanencia;

import br.com.startjob.acesso.core.domain.permanencia.EntradaAberta;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Alerta de permanência (PortariaOperacaoService.alertarPermanencias do legado): para cada cliente com
 * minutosAlertaPermanencia maior que zero, avisa no app quem entrou há mais desse tempo e não saiu.
 * Cada entrada é avisada uma vez (TB_ALERTA_PERMANENCIA). Entrada aberta há mais de 24 h é falta de
 * saída, não presença, e não gera aviso.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlertarPermanenciaUseCase {

    /** PortariaOperacaoService.PRESENCA_MAX_MINUTOS do legado. */
    static final int PRESENCA_MAX_MINUTOS = 24 * 60;

    private final AlertaPermanenciaGateway gateway;
    private final AppPushNotificationUseCase push;

    /** @return quantos alertas foram registrados */
    public int executar(LocalDateTime agora) {
        int total = 0;
        for (Map.Entry<Long, String> e : gateway.minutosPorCliente().entrySet()) {
            int minutos = inteiro(e.getValue());
            if (minutos <= 0) {
                continue;
            }
            try {
                total += alertarCliente(e.getKey(), Math.min(minutos, PRESENCA_MAX_MINUTOS), agora);
            } catch (Exception ex) {
                log.warn("Falha no alerta de permanência do cliente {}: {}", e.getKey(), ex.getMessage(), ex);
            }
        }
        return total;
    }

    private int alertarCliente(Long cliente, int minutos, LocalDateTime agora) {
        List<EntradaAberta> abertas = gateway.entradasAbertasSemAlerta(cliente,
                agora.minusMinutes(PRESENCA_MAX_MINUTOS), agora.minusMinutes(minutos));
        for (EntradaAberta entrada : abertas) {
            List<Long> destinos = new ArrayList<>(gateway.destinatariosDaPessoa(entrada.idPedestre()));
            if (destinos.isEmpty()) {
                destinos.addAll(gateway.gerenciaisDoCliente(cliente));
            }
            String nome = entrada.nome() == null || entrada.nome().isBlank() ? "Pedestre" : entrada.nome().trim();
            String titulo = "Ainda no local";
            String corpo = nome + " entrou e ainda não saiu";
            push.enviarParaPedestres(destinos, titulo, corpo,
                    AppPushNotificationUseCase.montarPayload("permanencia", "/historico", entrada.idAcesso(),
                            titulo, corpo));
            gateway.registrarAlerta(cliente, entrada.idAcesso(), agora);
        }
        return abertas.size();
    }

    static int inteiro(String v) {
        try {
            return v == null ? 0 : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

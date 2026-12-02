package br.com.startjob.acesso.core.usecase.notificacao;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.gateway.DeviceTokenGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Disparo de push FCM para eventos do app mobile.
 * Espelha o {@code AppPushNotificationService} do projeto legado.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AppPushNotificationUseCase {

    private final PedestreGateway pedestreGateway;
    private final DeviceTokenGateway deviceTokenGateway;
    private final PushNotificationClient pushNotificationClient;

    public void notificarAviso(AvisoApp aviso, boolean novo) {
        if (!novo || aviso == null || aviso.getCliente() == null || aviso.getCliente().getId() == null) {
            return;
        }
        try {
            String title = (aviso.getTitulo() != null && !aviso.getTitulo().trim().isEmpty())
                    ? aviso.getTitulo().trim()
                    : "Novo aviso";
            String body = resumirTexto(aviso.getDescricao(), "Confira o aviso no app");
            Map<String, String> data = montarPayload("aviso", "/avisos", aviso.getId(), title, body);
            List<Long> destinatarios = pedestreGateway.findIdsNotificaveisAppByCliente(aviso.getCliente().getId());
            enviarParaPedestres(destinatarios, title, body, data);
        } catch (Exception e) {
            log.warn("Falha ao enviar push de aviso id={}: {}", aviso.getId(), e.getMessage(), e);
        }
    }

    public void enviarParaPedestres(List<Long> idsPedestre, String title, String body, Map<String, String> data) {
        if (idsPedestre == null || idsPedestre.isEmpty()) {
            log.info("Push ignorado: nenhum destinatário informado");
            return;
        }
        Set<Long> unicos = new LinkedHashSet<>(idsPedestre);
        for (Long idPedestre : unicos) {
            if (idPedestre == null) {
                continue;
            }
            List<DeviceToken> tokens = deviceTokenGateway.findAtivosByPedestre(idPedestre);
            if (tokens == null || tokens.isEmpty()) {
                log.debug("Push ignorado para pedestreId={}: nenhum token FCM ativo em TB_DEVICE_TOKEN", idPedestre);
                continue;
            }
            log.info("Push para pedestreId={}: {} token(s) ativo(s)", idPedestre, tokens.size());
            for (DeviceToken deviceToken : tokens) {
                if (deviceToken == null || deviceToken.getFcmToken() == null || deviceToken.getFcmToken().trim().isEmpty()) {
                    continue;
                }
                String fcmToken = deviceToken.getFcmToken().trim();
                if (pareceTokenExpo(fcmToken)) {
                    log.warn("Token Expo detectado para pedestreId={}. Use getDevicePushTokenAsync() no app (build nativo), não getExpoPushTokenAsync().",
                            idPedestre);
                    continue;
                }
                PushSendResult result = pushNotificationClient.send(fcmToken, title, body, data);
                if (!result.success()) {
                    log.warn("Push falhou para pedestreId={}: {}",
                            idPedestre, result.error() != null ? result.error() : "erro desconhecido");
                    if (result.tokenInvalid()) {
                        invalidarTokenComSeguranca(fcmToken);
                    }
                }
            }
        }
    }

    private void invalidarTokenComSeguranca(String fcmToken) {
        try {
            deviceTokenGateway.invalidarPorFcmToken(fcmToken);
        } catch (Exception e) {
            log.warn("Falha ao marcar token FCM como inativo: {}", e.getMessage(), e);
        }
    }

    public static boolean pareceTokenExpo(String token) {
        if (token == null) {
            return false;
        }
        String t = token.trim();
        return t.startsWith("ExponentPushToken[") || t.startsWith("ExpoPushToken");
    }

    public static Map<String, String> montarPayload(String type, String screen, Long id, String title, String body) {
        Map<String, String> data = new HashMap<>();
        data.put("type", type);
        data.put("screen", screen);
        if (id != null) {
            data.put("id", String.valueOf(id));
        }
        if (title != null) {
            data.put("title", title);
        }
        if (body != null) {
            data.put("body", body);
        }
        return data;
    }

    static String resumirTexto(String texto, String fallback) {
        if (texto == null || texto.trim().isEmpty()) {
            return fallback;
        }
        String t = texto.trim().replaceAll("\\s+", " ");
        return t.length() > 180 ? t.substring(0, 177) + "..." : t;
    }
}

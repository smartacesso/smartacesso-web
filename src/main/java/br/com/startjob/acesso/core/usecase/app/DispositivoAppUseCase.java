package br.com.startjob.acesso.core.usecase.app;

import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.gateway.DeviceTokenGateway;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Token FCM do aparelho e diagnóstico de push (/device-token, /push/status e /push/test do legado). */
@Slf4j
@Component
@RequiredArgsConstructor
public class DispositivoAppUseCase {

    private static final Set<String> PLATAFORMAS = Set.of("android", "ios", "iphone", "ipad");

    private final DeviceTokenGateway tokens;
    private final PushNotificationClient push;

    public record Registro(boolean ok, Long pedestreId, int tokensAtivos, String tokenMascarado) {
    }

    public record TokenResumo(String platform, String appVersion, String tokenMascarado, boolean pareceExpoToken) {
    }

    public record Status(Long pedestreId, int tokensAtivos, List<TokenResumo> tokens) {
    }

    public Registro registrar(Long pedestreId, String fcmToken, String platform, String appVersion) {
        if (fcmToken == null || fcmToken.isBlank()) {
            throw AppApiException.invalido("fcmToken é obrigatório", "INVALID_PARAMS");
        }
        if (platform == null || !PLATAFORMAS.contains(platform.trim().toLowerCase(Locale.ROOT))) {
            throw AppApiException.invalido("platform deve ser ANDROID ou IOS", "INVALID_PARAMS");
        }
        String token = fcmToken.trim();
        if (AppPushNotificationUseCase.pareceTokenExpo(token)) {
            log.warn("Device token rejeitado (Expo): pedestreId={} token={}", pedestreId, mascarar(token));
            throw AppApiException.invalido("Token Expo nao e aceito. No app use Notifications.getDevicePushTokenAsync() "
                    + "em build nativo (expo run:android / EAS), nao getExpoPushTokenAsync() nem Expo Go",
                    "EXPO_TOKEN_NOT_SUPPORTED");
        }
        tokens.upsert(pedestreId, token, platform, appVersion);
        int ativos = tokens.findAtivosByPedestre(pedestreId).size();
        log.info("Device token registrado: pedestreId={} platform={} tokensAtivos={} token={}", pedestreId, platform,
                ativos, mascarar(token));
        return new Registro(true, pedestreId, ativos, mascarar(token));
    }

    /** Sem token, invalida todos os do pedestre (logout de todos os aparelhos). */
    public void remover(Long pedestreId, String fcmToken) {
        String token = fcmToken == null || fcmToken.isBlank() ? null : fcmToken.trim();
        tokens.invalidarPorPedestre(pedestreId, token);
        log.info("Device token invalidado: pedestreId={} {}", pedestreId,
                token != null ? "token=" + mascarar(token) : "todos os tokens");
    }

    public Status status(Long pedestreId) {
        List<TokenResumo> lista = tokens.findAtivosByPedestre(pedestreId).stream()
                .map(DispositivoAppUseCase::resumo).toList();
        return new Status(pedestreId, lista.size(), lista);
    }

    /** Push de teste para um token (só gerencial, conferido no controller). Devolve o messageId. */
    public String testar(String fcmToken, String title, String body) {
        if (fcmToken == null || fcmToken.isBlank()) {
            throw AppApiException.invalido("fcmToken é obrigatório", "INVALID_PARAMS");
        }
        String token = fcmToken.trim();
        if (AppPushNotificationUseCase.pareceTokenExpo(token)) {
            throw AppApiException.invalido(
                    "Token Expo invalido para Firebase Admin SDK. Use getDevicePushTokenAsync() no app.",
                    "EXPO_TOKEN_NOT_SUPPORTED");
        }
        String t = title != null && !title.isBlank() ? title.trim() : "Teste Smart Acesso";
        String b = body != null && !body.isBlank() ? body.trim() : "Push de teste do servidor";
        PushSendResult r = push.send(token, t, b, AppPushNotificationUseCase.montarPayload("aviso", "/avisos", null, t, b));
        if (!r.success()) {
            throw AppApiException.invalido(r.error() != null ? r.error() : "Falha ao enviar push", "PUSH_FAILED");
        }
        return r.messageId();
    }

    private static TokenResumo resumo(DeviceToken d) {
        return new TokenResumo(d.getPlatform(), d.getAppVersion(), mascarar(d.getFcmToken()),
                AppPushNotificationUseCase.pareceTokenExpo(d.getFcmToken()));
    }

    static String mascarar(String token) {
        if (token == null || token.length() <= 8) {
            return "***";
        }
        return token.substring(0, 4) + "..." + token.substring(token.length() - 4);
    }
}

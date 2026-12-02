package br.com.startjob.acesso.dataprovider.client;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.notificacao.FirebaseStatus;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cliente de envio de push via Firebase Cloud Messaging (Admin SDK).
 * Espelha {@code FirebaseConfig} + {@code FirebasePushService} do projeto legado.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class FirebasePushClient implements PushNotificationClient {

    public static final String SYSTEM_PROPERTY = "firebase.service.account.path";
    public static final String ENV_VARIABLE = "FIREBASE_SERVICE_ACCOUNT_PATH";

    private static final Pattern PROJECT_ID_PATTERN = Pattern.compile("\"project_id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Object INIT_LOCK = new Object();

    private final SmartAcessoProperties properties;
    private volatile boolean initialized;

    @Override
    public PushSendResult send(String fcmToken, String title, String body, Map<String, String> data) {
        if (fcmToken == null || fcmToken.trim().isEmpty()) {
            return PushSendResult.failure("Token FCM vazio", true);
        }
        if (!ensureInitialized()) {
            return PushSendResult.failure("Firebase não configurado no servidor", false);
        }

        try {
            Message.Builder builder = Message.builder().setToken(fcmToken.trim());
            if (title != null || body != null) {
                builder.setNotification(Notification.builder()
                        .setTitle(title)
                        .setBody(body)
                        .build());
            }
            if (data != null && !data.isEmpty()) {
                builder.putAllData(data);
            }

            String messageId = FirebaseMessaging.getInstance().send(builder.build());
            log.info("Push enviado com sucesso. messageId={}, token={}", messageId, maskToken(fcmToken));
            return PushSendResult.ok(messageId);
        } catch (FirebaseMessagingException e) {
            boolean tokenInvalid = isInvalidTokenError(e);
            log.warn("Falha ao enviar push: {} - {}, token={}",
                    e.getMessagingErrorCode(), e.getMessage(), maskToken(fcmToken), e);
            return PushSendResult.failure(e.getMessage(), tokenInvalid);
        } catch (Exception e) {
            log.error("Erro inesperado ao enviar push", e);
            return PushSendResult.failure(e.getMessage(), false);
        }
    }

    @Override
    public FirebaseStatus status() {
        String path = resolveServiceAccountPath();
        boolean pathConfigured = path != null;
        boolean fileExists = pathConfigured && new File(path).isFile();
        boolean ready = fileExists && ensureInitialized();
        return new FirebaseStatus(pathConfigured, fileExists, ready);
    }

    public String resolveServiceAccountPath() {
        String path = System.getProperty(SYSTEM_PROPERTY);
        if (isBlank(path) && properties != null && properties.getFirebase() != null) {
            path = properties.getFirebase().getServiceAccountPath();
        }
        if (isBlank(path)) {
            path = System.getenv(ENV_VARIABLE);
        }
        return isBlank(path) ? null : path.trim();
    }

    private boolean ensureInitialized() {
        if (initialized && !FirebaseApp.getApps().isEmpty()) {
            return true;
        }
        synchronized (INIT_LOCK) {
            if (initialized && !FirebaseApp.getApps().isEmpty()) {
                return true;
            }
            if (!FirebaseApp.getApps().isEmpty()) {
                initialized = true;
                return true;
            }
            String path = resolveServiceAccountPath();
            if (path == null) {
                log.debug("Service account Firebase não configurada (smartacesso.firebase.service-account-path / FIREBASE_SERVICE_ACCOUNT_PATH)");
                return false;
            }
            File file = new File(path);
            if (!file.isFile()) {
                log.warn("Arquivo service account Firebase não encontrado: {}", path);
                return false;
            }
            try (InputStream in = new FileInputStream(file)) {
                byte[] jsonBytes = in.readAllBytes();
                GoogleCredentials credentials = GoogleCredentials.fromStream(new ByteArrayInputStream(jsonBytes));
                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(credentials)
                        .build();
                if (FirebaseApp.getApps().isEmpty()) {
                    FirebaseApp.initializeApp(options);
                }
                initialized = true;
                log.info("Firebase Admin SDK inicializado. projectId={}", extrairProjectId(jsonBytes));
                return true;
            } catch (Exception e) {
                log.error("Falha ao inicializar Firebase Admin SDK", e);
                return false;
            }
        }
    }

    private boolean isInvalidTokenError(FirebaseMessagingException e) {
        MessagingErrorCode code = e.getMessagingErrorCode();
        return code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT;
    }

    private String extrairProjectId(byte[] jsonBytes) {
        try {
            String json = new String(jsonBytes, StandardCharsets.UTF_8);
            Matcher matcher = PROJECT_ID_PATTERN.matcher(json);
            return matcher.find() ? matcher.group(1) : "desconhecido";
        } catch (Exception e) {
            return "desconhecido";
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String maskToken(String token) {
        if (token == null || token.length() <= 8) {
            return "***";
        }
        return token.substring(0, 4) + "..." + token.substring(token.length() - 4);
    }
}

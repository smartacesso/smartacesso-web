package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.notificacao.FirebaseStatus;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;

import java.util.Map;

public interface PushNotificationClient {

    PushSendResult send(String fcmToken, String title, String body, Map<String, String> data);

    FirebaseStatus status();
}

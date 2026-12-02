package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;

import java.util.List;

public interface DeviceTokenGateway {

    List<DeviceToken> findAtivosByPedestre(Long idPedestre);

    DeviceToken upsert(Long idPedestre, String fcmToken, String platform, String appVersion);

    void invalidarPorPedestre(Long idPedestre, String fcmToken);

    void invalidarPorFcmToken(String fcmToken);
}

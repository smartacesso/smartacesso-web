package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;
import br.com.startjob.acesso.core.gateway.DeviceTokenGateway;
import br.com.startjob.acesso.dataprovider.entity.DeviceTokenEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.mapper.CycleAvoidingMappingContext;
import br.com.startjob.acesso.dataprovider.mapper.DeviceTokenMapper;
import br.com.startjob.acesso.dataprovider.repository.DeviceTokenRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Component
public class DeviceTokenGatewayImpl implements DeviceTokenGateway {

    private final DeviceTokenRepository deviceTokenRepository;
    private final PedestreRepository pedestreRepository;
    private final DeviceTokenMapper deviceTokenMapper;

    @Override
    @Transactional(readOnly = true)
    public List<DeviceToken> findAtivosByPedestre(Long idPedestre) {
        if (idPedestre == null) {
            return List.of();
        }
        return deviceTokenRepository.findAtivosByPedestre(idPedestre).stream()
                .map(entity -> deviceTokenMapper.toDomain(entity, new CycleAvoidingMappingContext()))
                .toList();
    }

    @Override
    @Transactional
    public DeviceToken upsert(Long idPedestre, String fcmToken, String platform, String appVersion) {
        if (idPedestre == null) {
            throw new IllegalArgumentException("idPedestre é obrigatório para registrar device token");
        }
        if (fcmToken == null || fcmToken.trim().isEmpty()) {
            throw new IllegalArgumentException("fcmToken é obrigatório para registrar device token");
        }
        String tokenNorm = fcmToken.trim();
        String platformNorm = normalizarPlatform(platform);
        String versionNorm = normalizarAppVersion(appVersion);
        LocalDateTime now = LocalDateTime.now();
        PedestreEntity pedestre = pedestreRepository.getReferenceById(idPedestre);

        List<DeviceTokenEntity> existing = deviceTokenRepository.findByFcmToken(tokenNorm);
        DeviceTokenEntity entity = existing.isEmpty() ? new DeviceTokenEntity() : existing.get(0);
        entity.setFcmToken(tokenNorm);
        entity.setPedestre(pedestre);
        entity.setPlatform(platformNorm != null ? platformNorm : "UNKNOWN");
        entity.setAppVersion(versionNorm);
        entity.setAtualizadoEm(now);
        entity.setAtivo(Boolean.TRUE);
        entity.setRemovido(false);

        DeviceTokenEntity saved = deviceTokenRepository.save(entity);
        return deviceTokenMapper.toDomain(saved, new CycleAvoidingMappingContext());
    }

    @Override
    @Transactional
    public void invalidarPorPedestre(Long idPedestre, String fcmToken) {
        if (idPedestre == null) {
            return;
        }
        List<DeviceTokenEntity> tokens;
        if (fcmToken != null && !fcmToken.trim().isEmpty()) {
            tokens = deviceTokenRepository.findByPedestreAndFcmToken(idPedestre, fcmToken.trim());
        } else {
            tokens = deviceTokenRepository.findAtivosByPedestre(idPedestre);
        }
        desativarTokens(tokens);
    }

    @Override
    @Transactional
    public void invalidarPorFcmToken(String fcmToken) {
        if (fcmToken == null || fcmToken.trim().isEmpty()) {
            return;
        }
        List<DeviceTokenEntity> tokens = deviceTokenRepository.findByFcmToken(fcmToken.trim());
        desativarTokens(tokens);
    }

    private void desativarTokens(List<DeviceTokenEntity> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (DeviceTokenEntity token : tokens) {
            token.setAtivo(Boolean.FALSE);
            token.setAtualizadoEm(now);
        }
        deviceTokenRepository.saveAll(tokens);
    }

    private String normalizarPlatform(String platform) {
        if (platform == null || platform.trim().isEmpty()) {
            return null;
        }
        String p = platform.trim().toLowerCase();
        if ("android".equals(p)) {
            return "ANDROID";
        }
        if ("ios".equals(p) || "iphone".equals(p) || "ipad".equals(p)) {
            return "IOS";
        }
        return platform.trim().toUpperCase();
    }

    private String normalizarAppVersion(String appVersion) {
        if (appVersion == null || appVersion.trim().isEmpty()) {
            return null;
        }
        String v = appVersion.trim();
        return v.length() > 50 ? v.substring(0, 50) : v;
    }
}

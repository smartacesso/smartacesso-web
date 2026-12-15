package br.com.startjob.acesso.core.domain.desktop;

import lombok.Builder;

import java.util.List;

/**
 * Representa um comando a ser despachado às estações desktop conectadas.
 */
@Builder
public record ComandoDesktop(
        String action,
        Long pedestreId,
        Boolean forcarReenvio,
        Boolean full,
        String deviceId,
        String identifier,
        Long usuarioId,
        String usuario,
        String jobId,
        List<String> devicesToSync,
        /** Período do SYNC_FACES (dd/MM/yyyy HH:mm), opcional. */
        String dataInicio,
        String dataFim
) {

    public static final String SYNC_ONE_FACE = "SYNC_ONE_FACE";
    public static final String SYNC_FACES = "SYNC_FACES";
    public static final String SYNC_ALL_FROM_WEB = "SYNC_ALL_FROM_WEB";
    public static final String SYNC_PARAMETROS = "SYNC_PARAMETROS";
    public static final String SYNC_SCHEDULES = "SYNC_SCHEDULES";
    public static final String SYNC_FINGERPRINTS = "SYNC_FINGERPRINTS";
    public static final String PUSH_ACCESSES_TO_WEB = "PUSH_ACCESSES_TO_WEB";
    public static final String REMOVE_VISITORS = "REMOVE_VISITORS";
    public static final String RETRY_HIKVISION = "RETRY_HIKVISION";
    public static final String GET_STATUS = "GET_STATUS";
    public static final String GET_JOB = "GET_JOB";
    public static final String REFRESH_INVENTORY = "REFRESH_INVENTORY";
    public static final String REFRESH_TURNSTILES = "REFRESH_TURNSTILES";
    public static final String APPLY_WEB_PREFERENCES = "APPLY_WEB_PREFERENCES";
    public static final String APPLY_STATION_CONFIG = "APPLY_STATION_CONFIG";
    public static final String CONNECT_ALL_TURNSTILES = "CONNECT_ALL_TURNSTILES";
    public static final String SYNC_LISTENERS = "SYNC_LISTENERS";
    public static final String SYNC_LISTENER = "SYNC_LISTENER";
    public static final String TEST_CAMERA = "TEST_CAMERA";
    public static final String SYNC_PHOTOS_FROM_WEB = "SYNC_PHOTOS_FROM_WEB";
    public static final String CLEAR_HIK_ERRORS = "CLEAR_HIK_ERRORS";
    public static final String ACCESS_NOTIFICATION = "ACCESS_NOTIFICATION";
    /** Baixa e instala agora a versão publicada ({@code identifier} = versão). */
    public static final String ATUALIZAR_ESTACAO = "ATUALIZAR_ESTACAO";
}

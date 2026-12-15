package br.com.startjob.acesso.entrypoint.websocket.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Envelope de comando enviado ao desktop pelo canal {@code /ws/comando/{clienteId}}.
 * Compatível com {@code WebSocketComandoTO} do legado e do Desktop Core.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebSocketComandoDTO {

    public static final String SYNC_FACES = "SYNC_FACES";
    public static final String SYNC_LISTENERS = "SYNC_LISTENERS";
    public static final String REMOVE_VISITORS = "REMOVE_VISITORS";
    public static final String REFRESH_INVENTORY = "REFRESH_INVENTORY";
    public static final String SYNC_ONE_FACE = "SYNC_ONE_FACE";
    public static final String SYNC_LISTENER = "SYNC_LISTENER";
    public static final String TEST_CAMERA = "TEST_CAMERA";
    public static final String GET_STATUS = "GET_STATUS";
    public static final String SYNC_SCHEDULES = "SYNC_SCHEDULES";
    public static final String SYNC_PHOTOS_FROM_WEB = "SYNC_PHOTOS_FROM_WEB";
    public static final String CLEAR_HIK_ERRORS = "CLEAR_HIK_ERRORS";
    public static final String REFRESH_TURNSTILES = "REFRESH_TURNSTILES";
    public static final String CONNECT_TURNSTILE = "CONNECT_TURNSTILE";
    public static final String DISCONNECT_TURNSTILE = "DISCONNECT_TURNSTILE";
    public static final String CONNECT_ALL_TURNSTILES = "CONNECT_ALL_TURNSTILES";
    public static final String RELEASE_TURNSTILE = "RELEASE_TURNSTILE";
    public static final String APPLY_WEB_PREFERENCES = "APPLY_WEB_PREFERENCES";
    public static final String SYNC_PARAMETROS = "SYNC_PARAMETROS";
    public static final String SYNC_FINGERPRINTS = "SYNC_FINGERPRINTS";
    public static final String VERIFY_INNER = "VERIFY_INNER";
    public static final String RESTART_INDEX = "RESTART_INDEX";
    public static final String CREATE_TURNSTILE = "CREATE_TURNSTILE";
    public static final String DELETE_TURNSTILE = "DELETE_TURNSTILE";
    public static final String SYNC_ALL_FROM_WEB = "SYNC_ALL_FROM_WEB";
    public static final String SYNC_PEDESTRIANS = "SYNC_PEDESTRIANS";
    public static final String PUSH_ACCESSES_TO_WEB = "PUSH_ACCESSES_TO_WEB";
    public static final String RETRY_HIKVISION = "RETRY_HIKVISION";
    public static final String GET_JOB = "GET_JOB";
    public static final String APPLY_STATION_CONFIG = "APPLY_STATION_CONFIG";
    public static final String ACCESS_NOTIFICATION = "ACCESS_NOTIFICATION";
    public static final String ATUALIZAR_ESTACAO = "ATUALIZAR_ESTACAO";

    private String action;
    private String requestId;
    private WebSocketComandoPayloadDTO payload;
}

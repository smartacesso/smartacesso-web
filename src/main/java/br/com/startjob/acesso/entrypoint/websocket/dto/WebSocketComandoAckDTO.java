package br.com.startjob.acesso.entrypoint.websocket.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.Map;

/**
 * Resposta (ACK) enviada pela estação desktop pelo canal {@code /ws/comando/{clienteId}}.
 * Compatível com {@code WebSocketComandoAckTO}.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebSocketComandoAckDTO {

    private String requestId;
    private String action;
    private boolean ok;
    private String status;
    private String message;
    private List<Map<String, Object>> devices;
    private Boolean hikivisionConfigured;
    private Boolean hikivisionOnline;
    private Integer cameraCount;
    private String deviceStatus;
    private List<Map<String, Object>> turnstiles;
    private Integer turnstileCount;
    private Boolean topDataOnline;
    private String jobId;
    private Integer percent;
    private String jobStatus;
    private Long usuarioId;
}

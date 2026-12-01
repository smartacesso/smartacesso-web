package br.com.startjob.acesso.entrypoint.websocket.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Payload de comando enviado ao desktop via {@code /ws/comando/{clienteId}}.
 * Compatível com {@code WebSocketComandoPayloadTO}.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebSocketComandoPayloadDTO {

    private List<String> devicesToSync;
    private String dataInicio;
    private String dataFim;
    private Long pedestreId;
    private String deviceId;
    private String identifier;
    private Integer innerNumber;
    private String portNumber;
    private String manufacturer;
    private Boolean full;
    private String jobId;
    private String usuario;
    private Long usuarioId;
    private String principalMode;
    private String topdataUrl;
    private String hikivisionBaseUrl;
    private String hikivisionUsername;
    private String hikivisionPassword;
    private List<ParametroComandoDTO> parametros;
    private String name;
    private String message;
    private String type;
    private Boolean authorized;
    private String base64Image;
    private Boolean forcarReenvio;
}

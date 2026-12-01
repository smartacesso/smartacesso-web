package br.com.startjob.acesso.entrypoint.websocket.dto;

import br.com.startjob.acesso.core.domain.pedestre.Biometria;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Horario;
import br.com.startjob.acesso.core.domain.regra.Regra;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Payload JSON enviado pelo canal {@code /ws/cadastro/{clienteId}} (e alias legado
 * {@code /ws/local/{clienteId}}), 100% compatível com {@code WebSocketPedestrianAccessTO}
 * consumido pelos clientes Desktop Core e Swing.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class WebSocketPedestrianAccessDTO {

    /**
     * Formato de data compatível tanto com o cliente Swing ({@code SimpleDateFormat("MMM dd, yyyy h:mm:ss a", Locale.US)})
     * quanto com o cliente Desktop Core ({@code FlexibleDateDeserializer}).
     */
    private static final DateTimeFormatter GSON_US_FORMATTER =
            DateTimeFormatter.ofPattern("MMM dd, yyyy h:mm:ss a", Locale.US);

    private Long id;
    private String name;
    private String cardNumber;
    private String tipo;
    private String status;
    private Boolean removido;
    private String cpf;
    private String rg;
    private Boolean sempreLiberado;
    private Boolean envioFacial;
    private Boolean reenvioFacialObrigatorio;
    private String fotoBase64;

    private Long idLocal;
    private String uuidLocal;
    private String uniqueId;
    private Long idEmpresa;
    private Long idTemp;

    private String lastAccessDirection;
    private Long lastAccessDateEpoch;
    private String lastAccessStatus;
    private String lastAccessEquipament;
    private String lastAccessCard;
    private String lastAccessLocation;
    private String lastAccessReason;

    private List<PedestreRegraDTO> pedestreRegras;
    private List<BiometriaDTO> biometrias;

    public static WebSocketPedestrianAccessDTO fromPedestre(
            Pedestre pedestre,
            boolean envioFacial,
            boolean reenvioFacialObrigatorio,
            boolean incluirFoto
    ) {
        WebSocketPedestrianAccessDTO dto = new WebSocketPedestrianAccessDTO();
        dto.setId(pedestre.getId());
        dto.setName(pedestre.getNome());
        dto.setCardNumber(pedestre.getCodigoCartaoAcesso());
        dto.setTipo(pedestre.getTipo() != null ? pedestre.getTipo().name() : null);
        dto.setStatus(pedestre.getStatus() != null ? pedestre.getStatus().name() : null);
        dto.setRemovido(Boolean.TRUE.equals(pedestre.getRemovido()));
        dto.setCpf(pedestre.getCpf());
        dto.setRg(pedestre.getRg());
        dto.setSempreLiberado(Boolean.TRUE.equals(pedestre.getSempreLiberado()));
        dto.setEnvioFacial(envioFacial);
        if (reenvioFacialObrigatorio) {
            dto.setReenvioFacialObrigatorio(Boolean.TRUE);
        }

        if (incluirFoto) {
            byte[] fotoBytes = pedestre.getFoto();
            dto.setFotoBase64(fotoBytes != null ? Base64.getEncoder().encodeToString(fotoBytes) : "");
        }

        dto.setUuidLocal(pedestre.getUuidLocal());
        dto.setUniqueId(pedestre.getUniqueId() != null ? pedestre.getUniqueId().toString() : null);

        Long idEmpresaEnvio = null;
        if (pedestre.getEmpresaVisitadaRef() != null && pedestre.getEmpresaVisitadaRef().getId() != null) {
            idEmpresaEnvio = pedestre.getEmpresaVisitadaRef().getId();
        } else if (pedestre.getEmpresa() != null && pedestre.getEmpresa().getId() != null) {
            idEmpresaEnvio = pedestre.getEmpresa().getId();
        }
        dto.setIdEmpresa(idEmpresaEnvio);

        if (pedestre.getRegras() != null) {
            dto.setPedestreRegras(pedestre.getRegras().stream()
                    .filter(Objects::nonNull)
                    .map(PedestreRegraDTO::fromDomain)
                    .toList());
        }

        if (pedestre.getBiometrias() != null) {
            dto.setBiometrias(pedestre.getBiometrias().stream()
                    .filter(Objects::nonNull)
                    .map(BiometriaDTO::fromDomain)
                    .toList());
        }

        return dto;
    }

    static String formatDate(LocalDate date) {
        return date == null ? null : date.atStartOfDay().format(GSON_US_FORMATTER);
    }

    static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.format(GSON_US_FORMATTER);
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PedestreRegraDTO {
        private Long id;
        private Long idRegra;
        private String validade;
        private Long qtdeDeCreditos;
        private Long qtdeTotalDeCreditos;
        private Long diasValidadeCredito;
        private String dataInicioPeriodo;
        private String dataFimPeriodo;
        private String dataInicioEscala3_3;
        private String tipo;
        private String tipoEscala;
        private String horarioInicioTurno;
        private List<HorarioDTO> horarios;

        public static PedestreRegraDTO fromDomain(PedestreRegra pr) {
            PedestreRegraDTO dto = new PedestreRegraDTO();
            dto.setId(pr.getId());
            Regra regra = pr.getRegra();
            if (regra != null) {
                dto.setIdRegra(regra.getId());
                dto.setTipo(regra.getTipo() != null ? regra.getTipo().name() : null);
                dto.setTipoEscala(regra.getTipoEscala() != null ? regra.getTipoEscala().name() : null);
                dto.setHorarioInicioTurno(formatDateTime(regra.getHorarioInicioTurno()));
            }
            dto.setValidade(formatDate(pr.getValidade()));
            dto.setQtdeDeCreditos(pr.getQtdeDeCreditos());
            dto.setQtdeTotalDeCreditos(pr.getQtdeTotalDeCreditos());
            dto.setDiasValidadeCredito(pr.getDiasValidadeCredito());
            dto.setDataInicioPeriodo(formatDate(pr.getDataInicioPeriodo()));
            dto.setDataFimPeriodo(formatDate(pr.getDataFimPeriodo()));
            dto.setDataInicioEscala3_3(formatDate(pr.getDataInicioEscala3_3()));

            if (pr.getHorarios() != null && regra != null && regra.getTipo() != null && regra.getTipo().usaHorarios()) {
                dto.setHorarios(pr.getHorarios().stream()
                        .filter(Objects::nonNull)
                        .map(HorarioDTO::fromDomain)
                        .toList());
            }
            return dto;
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class HorarioDTO {
        private Long id;
        private String nome;
        private String status;
        private String diasSemana;
        private String horarioInicio;
        private String horarioFim;
        private Boolean removed;
        private String dataRemovido;
        private Long qtdeDeCreditos;
        private Long idPedestreRegra;
        private String uniqueId;

        public static HorarioDTO fromDomain(Horario horario) {
            HorarioDTO dto = new HorarioDTO();
            dto.setId(horario.getId());
            dto.setNome(horario.getNome());
            dto.setStatus(horario.getStatus() != null ? horario.getStatus().name() : null);
            dto.setDiasSemana(horario.getDiasSemana());
            dto.setHorarioInicio(formatDateTime(horario.getHorarioInicio()));
            dto.setHorarioFim(formatDateTime(horario.getHorarioFim()));
            dto.setRemoved(horario.getRemovido());
            dto.setDataRemovido(formatDateTime(horario.getDataRemovido()));
            dto.setQtdeDeCreditos(horario.getQtdeDeCreditos());
            dto.setIdPedestreRegra(horario.getIdPedestreRegra());
            dto.setUniqueId(horario.getUniqueId() != null ? horario.getUniqueId().toString() : null);
            return dto;
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class BiometriaDTO {
        private String dedo;
        private String template;
        private String sample;

        public static BiometriaDTO fromDomain(Biometria biometria) {
            BiometriaDTO dto = new BiometriaDTO();
            dto.setDedo(biometria.getDedo() != null ? biometria.getDedo().name() : null);
            dto.setTemplate(biometria.getTemplate() != null
                    ? Base64.getEncoder().encodeToString(biometria.getTemplate())
                    : "");
            dto.setSample(biometria.getSample() != null
                    ? Base64.getEncoder().encodeToString(biometria.getSample())
                    : "");
            return dto;
        }
    }
}

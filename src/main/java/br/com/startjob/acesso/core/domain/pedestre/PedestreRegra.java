package br.com.startjob.acesso.core.domain.pedestre;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.regra.Horario;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDate;
import java.util.List;

@ToString(exclude = "pedestre")
@EqualsAndHashCode(callSuper = true, exclude = "pedestre")
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Setter
@Getter
public class PedestreRegra extends BaseDomain {

    private Long id;
    private Regra regra;
    private Pedestre pedestre;
    private LocalDate validade;
    private Long qtdeDeCreditos;
    private Long qtdeTotalDeCreditos;
    private Long diasValidadeCredito;
    private Boolean bloqueado;
    private LocalDate dataInicioPeriodo;
    private LocalDate dataFimPeriodo;
    private LocalDate dataInicioEscala3_3;
    private List<Horario> horarios;

    /**
     * Devolve a cota de entradas para regras que utilizam créditos (acesso único ou crédito).
     * Regras removidas ou que não utilizam créditos não são alteradas.
     */
    public void reporCreditoDeEntrada() {
        if (Boolean.TRUE.equals(getRemovido())) {
            return;
        }
        TipoRegra tipo = regra != null ? regra.getTipo() : null;
        if (tipo != null && !tipo.usaCreditos()) {
            return;
        }
        if (tipo == null && qtdeDeCreditos == null && qtdeTotalDeCreditos == null) {
            return;
        }
        long cota = 1L;
        if (qtdeTotalDeCreditos != null && qtdeTotalDeCreditos > 0) {
            cota = qtdeTotalDeCreditos;
        } else if (regra != null && regra.getQtdeDeCreditos() != null && regra.getQtdeDeCreditos() > 0) {
            cota = regra.getQtdeDeCreditos();
        }
        if (qtdeTotalDeCreditos == null || qtdeTotalDeCreditos <= 0) {
            this.qtdeTotalDeCreditos = cota;
        }
        this.qtdeDeCreditos = cota;
    }
}

package br.com.startjob.acesso.entrypoint.api.estacao;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.TimeZone;

/**
 * Datas como o Jackson do legado escreve para a estação (JacksonConfig: sem timestamp, fuso UTC do
 * Jackson): TIMESTAMP vira "2022-09-02T17:10:06.000+0000" (o horário local do servidor convertido para
 * UTC) e DATE vira "2022-09-02" (java.sql.Date). O Core da estação lê esses textos; mudar o formato aqui
 * desloca os horários lá.
 */
public final class DatasLegado {

    private DatasLegado() {
    }

    public static String instante(LocalDateTime valor) {
        if (valor == null) {
            return null;
        }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(Date.from(valor.atZone(ZoneId.systemDefault()).toInstant()));
    }

    public static String dia(LocalDate valor) {
        return valor == null ? null : valor.toString();
    }
}

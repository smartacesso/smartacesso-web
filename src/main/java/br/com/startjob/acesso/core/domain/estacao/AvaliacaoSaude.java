package br.com.startjob.acesso.core.domain.estacao;

import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.Catraca;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.EstadoCatraca;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.Situacao;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Situação de uma estação a partir do último batimento.
 *
 * <p>Os motivos de estação crítica são os do legado ({@code PortariaOperacaoService.motivosCritico}),
 * avaliados no momento do batimento. O legado grava o resultado em CRITICO/MOTIVO_CRITICO; aqui ele é
 * recalculado para a tela não depender de quem gravou a linha.
 *
 * <p>Sem batimento há mais de {@link #SEM_SINAL} a estação fica "sem sinal": o PC, o Core ou a
 * internet da portaria caíram, e os dados da linha são do último estado conhecido.
 */
public final class AvaliacaoSaude {

    /** O Core manda batimento a cada minuto. Mesmo limite do legado (BATIMENTO_CRITICO_MS). */
    public static final Duration SEM_SINAL = Duration.ofMinutes(3);
    static final int NAO_GIROU_CRITICO = 10;
    /** Acima disso o cursor do sincronismo e a regra de evento offline (cerca de 20 s) ficam errados. */
    static final long DESVIO_RELOGIO_CRITICO_SEG = 120L;
    /** Até aqui o legado mostra o relógio como "Certo". */
    static final long DESVIO_RELOGIO_TOLERADO_SEG = 5L;

    private AvaliacaoSaude() {
    }

    public static SaudeEstacao avaliar(BatimentoEstacao b, LocalDateTime agora, ZoneId zona) {
        List<Catraca> catracas = catracas(b.catracas());
        long desvio = b.desvioRelogioSeg() == null ? 0L : b.desvioRelogioSeg();
        LocalDateTime syncCadastros = data(b.syncPedestreEpoch(), desvio, zona);
        LocalDateTime envioAcessos = data(b.syncLogEpoch(), desvio, zona);

        List<String> motivos = new ArrayList<>();
        if (Boolean.FALSE.equals(b.coreOnline())) {
            motivos.add("Core parado");
        }
        if (!catracas.isEmpty() && !Boolean.TRUE.equals(b.topdataOnline())) {
            motivos.add("TopData parado");
        }
        List<String> desconectadas = catracas.stream()
                .filter(c -> c.estado() == EstadoCatraca.DESCONECTADA).map(Catraca::nome).toList();
        if (!desconectadas.isEmpty()) {
            motivos.add((desconectadas.size() == 1 ? "Catraca desconectada: " : "Catracas desconectadas: ")
                    + String.join(", ", desconectadas));
        }
        if (atrasado(syncCadastros, b.batimento(), b.syncIntervaloMin())) {
            motivos.add("Cadastros sem sincronizar desde " + horario(syncCadastros, b.batimento()));
        }
        if (atrasado(envioAcessos, b.batimento(), b.syncIntervaloMin())) {
            motivos.add("Acessos sem enviar desde " + horario(envioAcessos, b.batimento()));
        }
        int naoGirou = b.naoGirouUltimaHora() == null ? 0 : b.naoGirouUltimaHora();
        if (naoGirou >= NAO_GIROU_CRITICO) {
            motivos.add(naoGirou + " não girou na última hora");
        }
        if (Math.abs(desvio) > DESVIO_RELOGIO_CRITICO_SEG) {
            motivos.add(relogio(desvio));
        }
        if (Boolean.FALSE.equals(b.tempoRealConectado())) {
            motivos.add("Tempo real desconectado");
        }

        List<String> avisos = new ArrayList<>();
        if (naoGirou > 0 && naoGirou < NAO_GIROU_CRITICO) {
            avisos.add(naoGirou + " não girou na última hora");
        }
        if (Math.abs(desvio) > DESVIO_RELOGIO_TOLERADO_SEG && Math.abs(desvio) <= DESVIO_RELOGIO_CRITICO_SEG) {
            avisos.add(relogio(desvio));
        }
        if (b.semUniqueId() != null && b.semUniqueId() > 0) {
            avisos.add(b.semUniqueId() + (b.semUniqueId() == 1 ? " cadastro sem unique id" : " cadastros sem unique id"));
        }
        if (catracas.stream().anyMatch(c -> c.estado() == EstadoCatraca.MONITORADA)) {
            avisos.add("Catraca em modo monitorado");
        }

        long semBatimento = b.batimento() == null ? Long.MAX_VALUE
                : Math.max(0, Duration.between(b.batimento(), agora).toSeconds());
        Situacao situacao;
        if (!motivos.isEmpty()) {
            situacao = Situacao.CRITICA;
        } else if (semBatimento > SEM_SINAL.toSeconds()) {
            situacao = Situacao.SEM_SINAL;
        } else if (!avisos.isEmpty()) {
            situacao = Situacao.ATENCAO;
        } else {
            situacao = Situacao.OK;
        }

        return new SaudeEstacao(
                b.idEstacao(),
                b.nome() == null || b.nome().isBlank() ? "Estação " + b.idEstacao() : b.nome().trim(),
                situacao,
                List.copyOf(motivos),
                List.copyOf(avisos),
                b.batimento(),
                semBatimento,
                b.coreOnline(),
                b.topdataOnline(),
                b.tempoRealConectado(),
                b.versaoCore(),
                b.desvioRelogioSeg(),
                catracas,
                syncCadastros,
                envioAcessos,
                b.syncIntervaloMin(),
                data(b.ultimoEventoFacialEpoch(), desvio, zona),
                b.naoGirouUltimaHora(),
                b.pendCadastros(),
                b.pendAcessos(),
                b.pendConsumoCredito(),
                b.semUniqueId());
    }

    /** "nome:ESTADO;nome:ESTADO". O nome pode ter ':' e por isso o estado é o que vem depois do último. */
    static List<Catraca> catracas(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        List<Catraca> lista = new ArrayList<>();
        for (String parte : texto.split(";")) {
            String item = parte.trim();
            if (item.isEmpty()) {
                continue;
            }
            int sep = item.lastIndexOf(':');
            String nome = sep < 0 ? item : item.substring(0, sep).trim();
            String estado = sep < 0 ? "" : item.substring(sep + 1).trim();
            lista.add(new Catraca(nome.isEmpty() ? "Sem nome" : nome, switch (estado) {
                case "CONNECTED" -> EstadoCatraca.CONECTADA;
                case "DISCONNECTED" -> EstadoCatraca.DESCONECTADA;
                case "ONLY_ENABLED" -> EstadoCatraca.MONITORADA;
                default -> EstadoCatraca.DESCONHECIDO;
            }));
        }
        return List.copyOf(lista);
    }

    /** Mesmo critério do legado: mais de dois intervalos de sincronismo sem rodar. */
    private static boolean atrasado(LocalDateTime ultimo, LocalDateTime batimento, Integer intervaloMin) {
        if (ultimo == null || batimento == null || intervaloMin == null || intervaloMin <= 0) {
            return false;
        }
        return Duration.between(ultimo, batimento).toMinutes() > intervaloMin * 2L;
    }

    /** Epoch do relógio da estação, trazido para o relógio do servidor. */
    private static LocalDateTime data(Long epochMs, long desvioSeg, ZoneId zona) {
        if (epochMs == null || epochMs <= 0) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs - desvioSeg * 1000L), zona);
    }

    private static String horario(LocalDateTime quando, LocalDateTime referencia) {
        String hora = String.format("%02d:%02d", quando.getHour(), quando.getMinute());
        if (quando.toLocalDate().equals(referencia.toLocalDate())) {
            return hora;
        }
        return String.format("%02d/%02d %s", quando.getDayOfMonth(), quando.getMonthValue(), hora);
    }

    private static String relogio(long desvio) {
        return "Relógio " + (desvio > 0 ? "adiantado " : "atrasado ") + Math.abs(desvio) + " s";
    }
}

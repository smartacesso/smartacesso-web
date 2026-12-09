package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.permanencia.EntradaAberta;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface AlertaPermanenciaGateway {

    /** Valor do parâmetro minutosAlertaPermanencia por cliente (só os que têm o parâmetro). */
    Map<Long, String> minutosPorCliente();

    /** Entradas sem saída do cliente com data entre {@code desde} e {@code ate}, ainda não avisadas. */
    List<EntradaAberta> entradasAbertasSemAlerta(Long idCliente, LocalDateTime desde, LocalDateTime ate);

    /** Entradas sem saída do cliente com data entre {@code desde} e {@code ate}, avisadas ou não (tela de alertas). */
    List<EntradaAberta> entradasAbertas(Long idCliente, LocalDateTime desde, LocalDateTime ate);

    /** Responsáveis (perfil app RESPONSAVEL) e gerenciais da mesma empresa da pessoa. */
    List<Long> destinatariosDaPessoa(Long idPedestre);

    /** Gerenciais do app do cliente, quando a pessoa não tem ninguém. */
    List<Long> gerenciaisDoCliente(Long idCliente);

    void registrarAlerta(Long idCliente, Long idAcesso, LocalDateTime quando);
}

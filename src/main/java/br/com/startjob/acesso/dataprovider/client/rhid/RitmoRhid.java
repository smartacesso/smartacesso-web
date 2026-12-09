package br.com.startjob.acesso.dataprovider.client.rhid;

import lombok.extern.slf4j.Slf4j;

/**
 * Ritmo das chamadas ao RHID (RhidRateLimiter do legado): intervalo mínimo entre chamadas (1,5 s em escrita,
 * 0,4 s em leitura) e pausa crescente depois de 429, até 90 s, ou o Retry-After.
 */
@Slf4j
class RitmoRhid {

    static final long INTERVALO_ESCRITA_MS = 1_500L;
    static final long INTERVALO_LEITURA_MS = 400L;
    static final long PAUSA_BASE_429_MS = 5_000L;
    static final long PAUSA_MAX_429_MS = 90_000L;

    private long proximaMs;
    private long cooldownAteMs;

    void aguardar(boolean escrita) {
        long esperar = Math.max(proximaMs, cooldownAteMs) - System.currentTimeMillis();
        if (esperar > 0) {
            dormir(esperar);
        }
        proximaMs = System.currentTimeMillis() + (escrita ? INTERVALO_ESCRITA_MS : INTERVALO_LEITURA_MS);
    }

    void registrar429(int tentativa, String operacao, long retryAfterMs) {
        long pausa = retryAfterMs > 0 ? retryAfterMs
                : Math.min(PAUSA_MAX_429_MS, PAUSA_BASE_429_MS * (1L << Math.min(tentativa - 1, 4)));
        cooldownAteMs = Math.max(cooldownAteMs, System.currentTimeMillis() + pausa);
        proximaMs = Math.max(proximaMs, cooldownAteMs);
        log.debug("RHID 429 em {} (tentativa {}): aguardando {} ms", operacao, tentativa, pausa);
        dormir(pausa);
    }

    protected void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

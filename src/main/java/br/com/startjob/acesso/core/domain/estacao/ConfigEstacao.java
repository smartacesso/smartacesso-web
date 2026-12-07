package br.com.startjob.acesso.core.domain.estacao;

/**
 * Configuração do desktop da estação guardada na web (TB_CONFIGURACOES_DESKTOP): quem é a principal, onde
 * está o TopData e o acesso ISAPI da Hikvision. A senha ISAPI desce só para a própria estação, como no legado.
 */
public record ConfigEstacao(String principalMode, String topdataUrl, String hikivisionBaseUrl,
                            String hikivisionUsername, String hikivisionPassword) {

    public static final ConfigEstacao VAZIA = new ConfigEstacao(null, null, null, null, null);

    /** Alteração parcial: campo null não muda; senha em branco não apaga a gravada; modo em branco vira "auto". */
    public record Alteracao(String principalMode, String topdataUrl, String hikivisionBaseUrl,
                            String hikivisionUsername, String hikivisionPassword) {
    }
}

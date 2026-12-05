package br.com.startjob.acesso.core.domain.relatorio;

/** Contagem por chave (hora, dia ou equipamento) separada por resultado. */
public record Contagem(String chave, long liberados, long negados, long naoGirou) {

    public long total() {
        return liberados + negados + naoGirou;
    }

    public static Contagem vazia(String chave) {
        return new Contagem(chave, 0, 0, 0);
    }

    public Contagem somar(TipoAcesso tipo, long quantidade) {
        if (tipo == null) {
            return new Contagem(chave, liberados + quantidade, negados, naoGirou);
        }
        return switch (tipo) {
            case ATIVO -> new Contagem(chave, liberados + quantidade, negados, naoGirou);
            case INATIVO -> new Contagem(chave, liberados, negados + quantidade, naoGirou);
            case INDEFINIDO -> new Contagem(chave, liberados, negados, naoGirou + quantidade);
        };
    }
}

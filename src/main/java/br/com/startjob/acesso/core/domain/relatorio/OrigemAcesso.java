package br.com.startjob.acesso.core.domain.relatorio;

/** Quem gerou o acesso: pedestre, visitante ou liberação manual (acesso sem pedestre, como no legado). */
public enum OrigemAcesso {
    PEDESTRE,
    VISITANTE,
    LIBERACAO_MANUAL
}

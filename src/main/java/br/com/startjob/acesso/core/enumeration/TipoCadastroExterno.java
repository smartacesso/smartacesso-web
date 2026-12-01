package br.com.startjob.acesso.core.enumeration;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TipoCadastroExterno {

    FACIAL_EXTERNO_3FOTOS("Facial externo (3 fotos)"),
    FACIAL_LINK_PRECADASTRO("Link pré-cadastro"),
    FACIAL_LINK_CONVITE("Link convite"),
    TOTEM_VISITANTE("Totem"),
    CADASTRO_INTERNO_SIMPLIFICADO("Cadastro simplificado"),
    CADASTRO_INTERNO_COMPLETO("Cadastro completo"),
    APP_LOGIN("Login do app");

    private final String descricao;
}

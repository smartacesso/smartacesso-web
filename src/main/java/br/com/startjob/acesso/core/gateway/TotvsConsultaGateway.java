package br.com.startjob.acesso.core.gateway;

/** wsConsultaSQL / RealizarConsultaSQL do TOTVS RM (SOAP com Basic auth), como o RhidTotvsSoapClient do legado. */
public interface TotvsConsultaGateway {

    /** Devolve a resposta SOAP crua; o parser lê o NewDataSet. */
    String consultar(String url, String usuario, String senha, String codColigada, String codSentenca,
                     String codSistema, String parameters);
}

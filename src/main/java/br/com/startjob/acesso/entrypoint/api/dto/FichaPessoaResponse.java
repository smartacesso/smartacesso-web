package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.pedestre.FichaPessoa;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

/** Ficha da pessoa. {@code acessos} é nulo sem permissão de relatório do tipo da pessoa. */
public record FichaPessoaResponse(
        Long id,
        String nome,
        String tipo,
        String status,
        String matricula,
        String cartao,
        String empresa,
        String departamento,
        String centroCusto,
        String cargo,
        String empresaVisitada,
        String fotoBase64,
        boolean sempreLiberado,
        int biometrias,
        boolean acessoApp,
        LocalDateTime cadastradoEm,
        LocalDateTime alteradoEm,
        RegraResponse regra,
        List<String> avisos,
        AcessosResponse acessos
) {
    public record RegraResponse(String nome, String tipo, LocalDate validade, Long creditos, Long creditosTotais,
                                LocalDate inicioPeriodo, LocalDate fimPeriodo) {
    }

    public record AcessosResponse(int dias, LocalDateTime dentroDesde, LocalDateTime ultimaPassagem,
                                  long diasComAcesso, long liberados, long negados,
                                  List<ContagemResponse> porDia, List<ContagemResponse> motivosNegacao,
                                  List<AcessoLinhaResponse> ultimos) {
    }

    public static FichaPessoaResponse from(FichaPessoa f) {
        FichaPessoa.RegraAtual r = f.regra();
        FichaPessoa.Acessos a = f.acessos();
        return new FichaPessoaResponse(f.id(), f.nome(), f.tipo() == null ? null : f.tipo().name(),
                f.status() == null ? null : f.status().name(), f.matricula(), f.cartao(), f.empresa(),
                f.departamento(), f.centroCusto(), f.cargo(), f.empresaVisitada(),
                f.foto() == null ? null : Base64.getEncoder().encodeToString(f.foto()),
                f.sempreLiberado(), f.biometrias(), f.acessoApp(), f.cadastradoEm(), f.alteradoEm(),
                r == null ? null : new RegraResponse(r.nome(), r.tipo(), r.validade(), r.creditos(),
                        r.creditosTotais(), r.inicioPeriodo(), r.fimPeriodo()),
                f.avisos(),
                a == null ? null : new AcessosResponse(a.dias(), a.dentroDesde(), a.ultimaPassagem(),
                        a.diasComAcesso(), a.liberados(), a.negados(),
                        a.porDia().stream().map(ContagemResponse::from).toList(),
                        a.motivosNegacao().stream().map(ContagemResponse::from).toList(),
                        a.ultimos().stream().map(AcessoLinhaResponse::from).toList()));
    }
}

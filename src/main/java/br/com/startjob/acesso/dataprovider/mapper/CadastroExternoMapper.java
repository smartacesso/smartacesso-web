package br.com.startjob.acesso.dataprovider.mapper;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import org.mapstruct.Builder;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        uses = {ClienteMapper.class, EmpresaMapper.class, PedestreMapper.class},
        builder = @Builder(disableBuilder = true)
)
public interface CadastroExternoMapper {

    @Mapping(target = "cliente", qualifiedByName = "clienteResumo")
    @Mapping(target = "empresa", qualifiedByName = "empresaResumo")
    @Mapping(target = "pedestre", qualifiedByName = "pedestreResumo")
    @Mapping(target = "pedestreGerador", qualifiedByName = "pedestreResumo")
    CadastroExterno toDomain(final CadastroExternoEntity entity, @Context CycleAvoidingMappingContext context);

    CadastroExternoEntity toEntity(final CadastroExterno domain, @Context CycleAvoidingMappingContext context);
}

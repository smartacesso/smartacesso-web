package br.com.startjob.acesso.dataprovider.mapper;

import br.com.startjob.acesso.core.domain.permissao.WebPerfilPermissao;
import br.com.startjob.acesso.dataprovider.entity.WebPerfilPermissaoEntity;
import org.mapstruct.Builder;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        uses = {ClienteMapper.class},
        builder = @Builder(disableBuilder = true)
)
public interface WebPerfilPermissaoMapper {

    @Mapping(target = "cliente", qualifiedByName = "clienteResumo")
    WebPerfilPermissao toDomain(final WebPerfilPermissaoEntity entity, @Context CycleAvoidingMappingContext context);

    WebPerfilPermissaoEntity toEntity(final WebPerfilPermissao domain, @Context CycleAvoidingMappingContext context);
}

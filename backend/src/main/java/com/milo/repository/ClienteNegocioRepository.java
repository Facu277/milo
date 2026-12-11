package com.milo.repository;

import com.milo.domain.entity.ClienteNegocio;
import com.milo.domain.entity.ClienteNegocioId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Cartera de clientes por negocio (Ley 25.326 arts. 4 y 10). Es la ÚNICA vía por la que un
 * ADMIN accede a datos de clientes: siempre filtrada por su {@code negocioId}.
 */
public interface ClienteNegocioRepository extends JpaRepository<ClienteNegocio, ClienteNegocioId> {

    @Query("select cn from ClienteNegocio cn join fetch cn.cliente c "
            + "where cn.negocio.id = :negocioId order by c.anonimizado, c.nombreCompleto")
    List<ClienteNegocio> findCarteraDeNegocio(@Param("negocioId") UUID negocioId);

    @Query("select cn from ClienteNegocio cn join fetch cn.cliente "
            + "where cn.negocio.id = :negocioId and cn.cliente.id = :clienteId")
    Optional<ClienteNegocio> findEnCartera(@Param("negocioId") UUID negocioId, @Param("clienteId") UUID clienteId);

    @Query("select count(cn) from ClienteNegocio cn where cn.negocio.id = :negocioId")
    long contarDeNegocio(@Param("negocioId") UUID negocioId);

    // ------------------------------------------------------------------
    // Derechos ARCO del propio cliente (PrivacidadArcoService)
    // ------------------------------------------------------------------

    /** Negocios con los que el cliente está vinculado (exportación ARCO), del más antiguo al más nuevo. */
    @Query("select cn from ClienteNegocio cn join fetch cn.negocio "
            + "where cn.cliente.id = :clienteId order by cn.primerTurnoAt")
    List<ClienteNegocio> findVinculosDeCliente(@Param("clienteId") UUID clienteId);

    /**
     * Supresión ARCO: borra las notas internas que cada negocio registró sobre el cliente. El
     * vínculo se conserva (historial contable del negocio, mostrado como "Usuario Anonimizado").
     *
     * @return cantidad de vínculos del cliente (todos se actualizan)
     */
    @Modifying(flushAutomatically = true)
    @Query("update ClienteNegocio cn set cn.notasInternas = null where cn.id.clienteId = :clienteId")
    int limpiarNotasDeCliente(@Param("clienteId") UUID clienteId);
}

package it.govpay.portal.repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.model.StatoPendenza;

/**
 * Letture del portale sulle pendenze del modello v3. Una pendenza senza opzione di pagamento
 * non e' mai restituita.
 */
@Repository
public interface PendenzaPortaleRepository extends JpaRepository<Pendenza, Long> {

    /**
     * Pendenze del dominio di cui il soggetto e' il debitore dell'opzione di pagamento, negli
     * stati indicati, dalla piu' recente.
     */
    @Query("""
            select p from Pendenza p
              join p.opzionePagamento o
              join o.pdDebitore pd
              join pd.debitore d
            where p.idDominio = :idDominio
              and upper(d.identificativo) = upper(:identificativo)
              and p.stato in :stati
            order by p.dataCreazione desc, p.id desc""")
    List<Pendenza> findDelDebitore(@Param("idDominio") Long idDominio,
            @Param("identificativo") String identificativo,
            @Param("stati") Collection<StatoPendenza> stati);

    /**
     * Pendenze non eseguite del dominio, con scadenza anteriore a {@code ora}, di cui il
     * soggetto e' il debitore dell'opzione di pagamento, dalla piu' recente.
     */
    @Query("""
            select p from Pendenza p
              join p.opzionePagamento o
              join o.pdDebitore pd
              join pd.debitore d
            where p.idDominio = :idDominio
              and upper(d.identificativo) = upper(:identificativo)
              and p.stato = it.govpay.pendenze.model.StatoPendenza.NON_ESEGUITO
              and p.dataScadenzaAvviso < :ora
            order by p.dataCreazione desc, p.id desc""")
    List<Pendenza> findScaduteDelDebitore(@Param("idDominio") Long idDominio,
            @Param("identificativo") String identificativo, @Param("ora") OffsetDateTime ora);

    Optional<Pendenza> findByIdDominioAndNumeroAvvisoAndOpzionePagamentoIsNotNull(Long idDominio,
            String numeroAvviso);

    boolean existsByIdDominioAndNumeroAvvisoAndIdSessioneAndOpzionePagamentoIsNotNull(Long idDominio,
            String numeroAvviso, String idSessione);

    boolean existsByIdDominioAndIuvAndIdSessioneAndOpzionePagamentoIsNotNull(Long idDominio, String iuv,
            String idSessione);
}

package it.govpay.portal.repository;

import java.time.LocalDate;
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
     * Pendenze non eseguite del dominio, scadute, di cui il soggetto e' il debitore
     * dell'opzione di pagamento, dalla piu' recente. E' scaduta la pendenza con la scadenza
     * propria anteriore a {@code inizioGiorno} (mezzanotte del giorno corrente) o la cui opzione
     * ha la scadenza anteriore a {@code oggi}: scaduta solo dal giorno dopo la data di scadenza.
     * Ogni confronto e' protetto da {@code is not null}, cosi' una scadenza assente non rende
     * scaduta la pendenza.
     */
    @Query("""
            select p from Pendenza p
              join p.opzionePagamento o
              join o.pdDebitore pd
              join pd.debitore d
            where p.idDominio = :idDominio
              and upper(d.identificativo) = upper(:identificativo)
              and p.stato = it.govpay.pendenze.model.StatoPendenza.NON_ESEGUITO
              and ((p.dataScadenza is not null and p.dataScadenza < :inizioGiorno)
                   or (o.dataScadenza is not null and o.dataScadenza < :oggi))
            order by p.dataCreazione desc, p.id desc""")
    List<Pendenza> findScaduteDelDebitore(@Param("idDominio") Long idDominio,
            @Param("identificativo") String identificativo,
            @Param("inizioGiorno") OffsetDateTime inizioGiorno, @Param("oggi") LocalDate oggi);

    Optional<Pendenza> findByIdDominioAndNumeroAvvisoAndOpzionePagamentoIsNotNull(Long idDominio,
            String numeroAvviso);

    boolean existsByIdDominioAndNumeroAvvisoAndIdSessioneAndOpzionePagamentoIsNotNull(Long idDominio,
            String numeroAvviso, String idSessione);

    boolean existsByIdDominioAndIuvAndIdSessioneAndOpzionePagamentoIsNotNull(Long idDominio, String iuv,
            String idSessione);
}

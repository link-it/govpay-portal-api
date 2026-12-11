package it.govpay.portal.repository;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import it.govpay.common.utils.DateTimePatterns;
import it.govpay.portal.entity.StatoVersamento;
import it.govpay.portal.entity.Versamento;

@Repository
public interface VersamentoRepository extends JpaRepository<Versamento, Long>, JpaSpecificationExecutor<Versamento> {

    Optional<Versamento> findByApplicazioneCodApplicazioneAndCodVersamentoEnte(
            String codApplicazione, String codVersamentoEnte);

    Optional<Versamento> findByDominioCodDominioAndIuvVersamento(String codDominio, String iuvVersamento);

    List<Versamento> findByDebitoreIdentificativo(String debitoreIdentificativo);

    List<Versamento> findByStatoVersamento(StatoVersamento statoVersamento);

    List<Versamento> findByDominioIdAndStatoVersamento(Long idDominio, StatoVersamento statoVersamento);

    /*
     * Letture del portale. Restituiscono solo le pendenze pubblicate (Issue #63, link-it/govpay#914):
     * data di pubblicazione assente o non successiva a :ora. Le date sul database sono in ora
     * Europe/Rome: :ora va calcolata con ora().
     */

    /** Condizione JPQL di pendenza pubblicata, sull'alias {@code v}. */
    String PUBBLICATA = " (v.dataPubblicazione is null or v.dataPubblicazione <= :ora) ";

    /** Momento attuale in ora Europe/Rome, da confrontare con le date sul database. */
    static LocalDateTime ora() {
        return LocalDateTime.now(ZoneId.of(DateTimePatterns.DEFAULT_TIME_ZONE));
    }

    /** Pendenze pubblicate del dominio di cui il soggetto e' il debitore, dalla piu' recente. */
    @Query("select v from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.debitoreIdentificativo = :debitore and" + PUBBLICATA
            + "order by v.dataCreazione desc, v.id desc")
    List<Versamento> findPubblicateDelDebitore(@Param("codDominio") String codDominio,
            @Param("debitore") String debitoreIdentificativo, @Param("ora") LocalDateTime ora);

    /** Come {@link #findPubblicateDelDebitore} nello stato indicato. */
    @Query("select v from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.debitoreIdentificativo = :debitore and v.statoVersamento = :stato and" + PUBBLICATA
            + "order by v.dataCreazione desc, v.id desc")
    List<Versamento> findPubblicateDelDebitoreNelloStato(@Param("codDominio") String codDominio,
            @Param("debitore") String debitoreIdentificativo, @Param("stato") StatoVersamento statoVersamento,
            @Param("ora") LocalDateTime ora);

    /** Pendenze pubblicate scadute del debitore: non eseguite, con data di scadenza anteriore a :ora. */
    @Query("select v from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.debitoreIdentificativo = :debitore"
            + " and v.statoVersamento = it.govpay.portal.entity.StatoVersamento.NON_ESEGUITO"
            + " and v.dataScadenza < :ora and" + PUBBLICATA
            + "order by v.dataCreazione desc, v.id desc")
    List<Versamento> findScadutePubblicateDelDebitore(@Param("codDominio") String codDominio,
            @Param("debitore") String debitoreIdentificativo, @Param("ora") LocalDateTime ora);

    /** Pendenza pubblicata del dominio con il numero avviso indicato. */
    @Query("select v from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.numeroAvviso = :numeroAvviso and" + PUBBLICATA)
    Optional<Versamento> findPubblicataPerNumeroAvviso(@Param("codDominio") String codDominio,
            @Param("numeroAvviso") String numeroAvviso, @Param("ora") LocalDateTime ora);

    /** Indica se esiste una pendenza pubblicata con il numero avviso e la sessione indicati. */
    @Query("select count(v) > 0 from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.numeroAvviso = :numeroAvviso and v.idSessione = :idSessione and" + PUBBLICATA)
    boolean existsPubblicataPerNumeroAvvisoESessione(@Param("codDominio") String codDominio,
            @Param("numeroAvviso") String numeroAvviso, @Param("idSessione") String idSessione,
            @Param("ora") LocalDateTime ora);

    /** Come {@link #existsPubblicataPerNumeroAvvisoESessione} con lo IUV al posto del numero avviso. */
    @Query("select count(v) > 0 from Versamento v where v.dominio.codDominio = :codDominio"
            + " and v.iuvVersamento = :iuv and v.idSessione = :idSessione and" + PUBBLICATA)
    boolean existsPubblicataPerIuvESessione(@Param("codDominio") String codDominio,
            @Param("iuv") String iuv, @Param("idSessione") String idSessione,
            @Param("ora") LocalDateTime ora);
}

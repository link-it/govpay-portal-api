package it.govpay.portal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import it.govpay.pendenze.entity.Rpt;

@Repository
public interface RicevutaPortaleRepository extends JpaRepository<Rpt, Long> {

    /**
     * RPT con RT acquisita ({@code xml_rt IS NOT NULL}) piu' recente per la pendenza.
     * Un filtro sulla sola data non basta: su PostgreSQL un {@code ORDER BY ... DESC} antepone
     * i NULL, quindi un tentativo di pagamento ancora pendente (nessuna RT, data nulla)
     * precederebbe una RT gia' disponibile.
     */
    Optional<Rpt> findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(Long idVersamento);
}

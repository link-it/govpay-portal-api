package it.govpay.portal.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import it.govpay.portal.entity.TipoVersamentoDominio;

/**
 * I dati sono inseriti con SQL: lo schema di test e' quello reale e le entita'
 * dell'anagrafica non mappano tutte le colonne obbligatorie.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Sql("/db/dati/tipi-versamento-form-portale.sql")
class TipoVersamentoDominioRepositoryTest {

    private static final long ID_DOMINIO = 100L;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TipoVersamentoDominioRepository repository;

    private void associa(long idTipoVersamento, Boolean pagAbilitato) {
        jdbc.update("INSERT INTO tipi_vers_domini (id_dominio, id_tipo_versamento, abilitato, pag_abilitato,"
                + " pag_form_tipo, pag_form_definizione) VALUES (?, ?, true, ?, 'formTipo', 'formDef')",
                ID_DOMINIO, idTipoVersamento, pagAbilitato);
    }

    @Test
    @DisplayName("findByDominioIdAndAbilitatoWithFormPortale dovrebbe restituire risultati ordinati per descrizione ASC")
    void shouldReturnResultsOrderedByDescrizioneAsc() {
        associa(101, true);
        associa(102, true);
        associa(103, true);

        List<TipoVersamentoDominio> result = repository.findByDominioIdAndAbilitatoWithFormPortale(ID_DOMINIO, true);

        assertEquals(3, result.size());
        assertEquals("Aaa - Primo tipo", result.get(0).getTipoVersamento().getDescrizione());
        assertEquals("Mmm - Tipo intermedio", result.get(1).getTipoVersamento().getDescrizione());
        assertEquals("Zzz - Ultimo tipo", result.get(2).getTipoVersamento().getDescrizione());
    }

    @Test
    @DisplayName("findByDominioIdAndAbilitatoWithFormPortale dovrebbe escludere tipi con pagAbilitato false o null")
    void shouldExcludeTipiWithPagAbilitatoFalseOrNull() {
        associa(104, true);
        associa(105, false);
        associa(106, null);

        List<TipoVersamentoDominio> result = repository.findByDominioIdAndAbilitatoWithFormPortale(ID_DOMINIO, true);

        assertEquals(1, result.size());
        assertEquals("Tipo abilitato", result.get(0).getTipoVersamento().getDescrizione());
    }
}

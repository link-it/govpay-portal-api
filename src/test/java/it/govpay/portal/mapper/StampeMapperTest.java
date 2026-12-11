package it.govpay.portal.mapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import it.govpay.portal.config.GovPayStampeClientConfig;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.entity.StatoVersamento;
import it.govpay.portal.entity.Stazione;
import it.govpay.portal.entity.Versamento;
import it.govpay.portal.model.LinguaSecondaria;
import it.govpay.portal.repository.DominioLogoRepository;
import it.govpay.stampe.client.model.Languages;
import it.govpay.stampe.client.model.PaymentNotice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class StampeMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Mock
    private DominioLogoRepository dominioLogoRepository;

    private final GovPayStampeClientConfig stampeConfig = new GovPayStampeClientConfig();

    private StampeMapper stampeMapper;

    private Dominio dominio;
    private Stazione stazione;
    private Versamento versamento;

    @BeforeEach
    void setUp() {
        stampeMapper = new StampeMapper(dominioLogoRepository, stampeConfig);

        stazione = Stazione.builder()
                .id(1L)
                .codStazione("12345678901_01")
                .abilitato(true)
                .build();

        dominio = Dominio.builder()
                .id(1L)
                .codDominio("12345678901")
                .ragioneSociale("Comune di Test")
                .stazione(stazione)
                .cbill("ABCDE")
                .build();

        versamento = Versamento.builder()
                .id(1L)
                .dominio(dominio)
                .numeroAvviso("123456789012345678")
                .iuvVersamento("01234567890123456")
                .importoTotale(150.50)
                .debitoreIdentificativo("RSSMRA80A01H501U")
                .debitoreAnagrafica("Mario Rossi")
                .debitoreIndirizzo("Via Roma")
                .debitoreCivico("1")
                .debitoreCap("00100")
                .debitoreLocalita("Roma")
                .debitoreProvincia("RM")
                .causaleVersamento("Pagamento TARI 2024")
                .dataScadenza(LocalDateTime.of(2024, 12, 31, 23, 59))
                .statoVersamento(StatoVersamento.NON_ESEGUITO)
                .singoliVersamenti(new ArrayList<>())
                .build();
    }

    @Nested
    @DisplayName("toPaymentNotice Tests")
    class ToPaymentNoticeTests {

        @Test
        @DisplayName("Dovrebbe creare PaymentNotice con tutti i dati completi")
        void shouldCreatePaymentNoticeWithCompleteData() {
            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertNotNull(notice);
            assertEquals(Languages.IT, notice.getLanguage());
            assertEquals("Pagamento TARI 2024", notice.getTitle());

            // Creditor
            assertNotNull(notice.getCreditor());
            assertEquals("12345678901", notice.getCreditor().getFiscalCode());
            assertEquals("Comune di Test", notice.getCreditor().getBusinessName());
            assertEquals("ABCDE", notice.getCreditor().getCbillCode());

            // Debtor
            assertNotNull(notice.getDebtor());
            assertEquals("RSSMRA80A01H501U", notice.getDebtor().getFiscalCode());
            assertEquals("Mario Rossi", notice.getDebtor().getFullName());
            assertEquals("Via Roma, 1", notice.getDebtor().getAddressLine1());
            assertEquals("00100 Roma (RM)", notice.getDebtor().getAddressLine2());

            // Full amount
            assertNotNull(notice.getFull());
            assertEquals(150.50, notice.getFull().getAmount());
            assertEquals("123456789012345678", notice.getFull().getNoticeNumber());
            assertNotNull(notice.getFull().getQrcode());
            assertNotNull(notice.getFull().getDueDate());

            // Postal disabled
            assertFalse(notice.getPostal());
        }

        @Test
        @DisplayName("Dovrebbe gestire versamento senza indirizzo debitore")
        void shouldHandleVersamentoWithoutDebtorAddress() {
            versamento.setDebitoreIndirizzo(null);
            versamento.setDebitoreCivico(null);
            versamento.setDebitoreLocalita(null);
            versamento.setDebitoreCap(null);
            versamento.setDebitoreProvincia(null);

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertNotNull(notice.getDebtor());
            assertNull(notice.getDebtor().getAddressLine1());
            assertNull(notice.getDebtor().getAddressLine2());
        }

        @Test
        @DisplayName("Dovrebbe gestire versamento senza data scadenza")
        void shouldHandleVersamentoWithoutDueDate() {
            versamento.setDataScadenza(null);

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertNull(notice.getFull().getDueDate());
        }

        @Test
        @DisplayName("Dovrebbe gestire dominio senza cbill")
        void shouldHandleDominioWithoutCbill() {
            dominio.setCbill(null);

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertNull(notice.getCreditor().getCbillCode());
        }
    }

    @Nested
    @DisplayName("Avviso bilingue e informativa importo (#59)")
    class AvvisoBilingueTests {

        @ParameterizedTest(name = "{0}")
        @CsvSource({
                "EN, EN, TARI 2026 - balance",
                "DE, DE, Müllgebühr 2026 - Saldo",
                "FR, FR, Taxe ordures 2026 - solde",
                "SL, SL, Odvoz odpadkov 2026 - poračun"
        })
        @DisplayName("L'oggetto del pagamento tradotto e' la causale tradotta della pendenza")
        void causaleTradottaDalleProprieta(LinguaSecondaria lingua, Languages attesa, String causaleTradotta) {
            versamento.setProprieta(JSON.createObjectNode()
                    .put("linguaSecondariaCausale", causaleTradotta).toString());

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, lingua);

            assertEquals("Pagamento TARI 2024", notice.getTitle());
            assertNotNull(notice.getSecondLanguage());
            assertTrue(notice.getSecondLanguage().getBilinguism());
            assertEquals(attesa, notice.getSecondLanguage().getLanguage());
            assertEquals(causaleTradotta, notice.getSecondLanguage().getTitle());
        }

        @Test
        @DisplayName("Senza causale tradotta l'avviso e' solo in italiano")
        void senzaCausaleTradottaSoloItaliano() {
            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.EN);

            assertEquals("Pagamento TARI 2024", notice.getTitle());
            assertNull(notice.getSecondLanguage());
        }

        @Test
        @DisplayName("Causale tradotta vuota o non testuale: avviso solo in italiano")
        void causaleTradottaVuotaSoloItaliano() {
            versamento.setProprieta("{\"linguaSecondariaCausale\": \"  \"}");
            assertNull(stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.DE).getSecondLanguage());

            versamento.setProprieta("{\"linguaSecondariaCausale\": 12}");
            assertNull(stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.DE).getSecondLanguage());
        }

        @Test
        @DisplayName("Proprieta' non leggibili: avviso solo in italiano")
        void proprietaMalformateSoloItaliano() {
            versamento.setProprieta("{non e' json");

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.EN);

            assertNull(notice.getSecondLanguage());
            assertNull(notice.getInformativaImporto());
        }

        @Test
        @DisplayName("LinguaSecondaria.FALSE: nessuna seconda lingua")
        void linguaFalseNessunaSecondaLingua() {
            versamento.setProprieta("{\"linguaSecondariaCausale\": \"TARI 2026\"}");

            assertNull(stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.FALSE).getSecondLanguage());
            assertNull(stampeMapper.toPaymentNotice(versamento, null).getSecondLanguage());
        }

        @Test
        @DisplayName("Informative sull'importo lette dalle proprieta' della pendenza")
        void informativeImportoDalleProprieta() {
            versamento.setProprieta(JSON.createObjectNode()
                    .put("linguaSecondariaCausale", "TARI 2026 - balance")
                    .put("informativaImportoAvviso", "Importo comprensivo di sanzioni")
                    .put("linguaSecondariaInformativaImportoAvviso", "Amount including penalties")
                    .toString());

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.EN);

            assertEquals("Importo comprensivo di sanzioni", notice.getInformativaImporto());
            assertEquals("Amount including penalties", notice.getSecondLanguage().getInformativaImporto());
        }

        @Test
        @DisplayName("Informativa vuota passata vuota (stampe-api la omette), assente resta null")
        void informativaVuotaOAssente() {
            assertNull(stampeMapper.toPaymentNotice(versamento, null).getInformativaImporto());

            versamento.setProprieta("{\"informativaImportoAvviso\": \"\"}");
            assertEquals("", stampeMapper.toPaymentNotice(versamento, null).getInformativaImporto());
        }

        @Test
        @DisplayName("Causale tradotta senza informativa tradotta: informativa della seconda lingua assente")
        void informativaTradottaAssente() {
            versamento.setProprieta("{\"linguaSecondariaCausale\": \"TARI 2026\"}");

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.EN);

            assertNull(notice.getInformativaImporto());
            assertNull(notice.getSecondLanguage().getInformativaImporto());
        }
    }

    @Nested
    @DisplayName("Data di scadenza dell'avviso con la precedenza del core (issue #44)")
    class DataScadenzaAvvisoTests {

        private static final LocalDate DATA_AVVISO = LocalDate.of(2025, 3, 10);
        private static final LocalDate VALIDITA = LocalDate.of(2025, 2, 28);
        private static final LocalDate SCADENZA = LocalDate.of(2024, 12, 31);

        @Test
        @DisplayName("Solo dataScadenza: avviso identico a prima")
        void soloDataScadenza() {
            assertEquals(SCADENZA, dueDate());
            assertEquals("2024-12-31", json(stampeMapper.toPaymentNotice(versamento, null))
                    .get("full").get("due_date").asString());
        }

        @Test
        @DisplayName("dataValidita prevale su dataScadenza")
        void dataValiditaPrevaleSuScadenza() {
            versamento.setDataValidita(VALIDITA.atTime(23, 59, 59));

            assertEquals(VALIDITA, dueDate());
        }

        @Test
        @DisplayName("dataValidita senza dataScadenza")
        void soloDataValidita() {
            versamento.setDataScadenza(null);
            versamento.setDataValidita(VALIDITA.atStartOfDay());

            assertEquals(VALIDITA, dueDate());
        }

        @Test
        @DisplayName("La proprieta' dataScandenzaAvviso prevale su dataValidita e dataScadenza")
        void dataScandenzaAvvisoPrevale() {
            versamento.setDataValidita(VALIDITA.atStartOfDay());
            versamento.setProprieta("{\"dataScandenzaAvviso\":\"2025-03-10T00:00\"}");

            assertEquals(DATA_AVVISO, dueDate());
        }

        @Test
        @DisplayName("dataScandenzaAvviso salvata come sola data o come timestamp")
        void dataScandenzaAvvisoAltriFormati() {
            versamento.setProprieta("{\"dataScandenzaAvviso\":\"2025-03-10\"}");
            assertEquals(DATA_AVVISO, dueDate());

            // 2025-03-09T23:30Z = 2025-03-10 00:30 in ora italiana
            versamento.setProprieta("{\"dataScandenzaAvviso\":1741563000000}");
            assertEquals(DATA_AVVISO, dueDate());
        }

        @Test
        @DisplayName("nascondiDataScadenzaAvviso=true: nessuna data, anche con le altre valorizzate")
        void nascondiDataScadenzaAvviso() {
            versamento.setDataValidita(VALIDITA.atStartOfDay());
            versamento.setProprieta("{\"nascondiDataScadenzaAvviso\":true,\"dataScandenzaAvviso\":\"2025-03-10T00:00\"}");

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertNull(notice.getFull().getDueDate());
            JsonNode dueDate = json(notice).get("full").path("due_date");
            assertTrue(dueDate.isMissingNode() || dueDate.isNull(), "due_date: " + dueDate);
        }

        @Test
        @DisplayName("nascondiDataScadenzaAvviso=false non cambia la precedenza")
        void nascondiDataScadenzaAvvisoFalse() {
            versamento.setProprieta("{\"nascondiDataScadenzaAvviso\":false}");

            assertEquals(SCADENZA, dueDate());
        }

        @Test
        @DisplayName("Proprieta' assenti, vuote, di altro tipo o non valide sono ignorate")
        void proprietaIgnorate() {
            for (String proprieta : new String[] { null, "", "{}", "{\"linguaSecondaria\":\"en\"}",
                    "{\"dataScandenzaAvviso\":null}", "{\"dataScandenzaAvviso\":\"non-una-data\"}",
                    "{\"dataScandenzaAvviso\":\"2025-02-30T00:00\"}", "[]", "{non json" }) {
                versamento.setProprieta(proprieta);
                assertEquals(SCADENZA, dueDate(), "proprieta: " + proprieta);
            }
        }

        @Test
        @DisplayName("Senza date: nessuna data sull'avviso")
        void senzaDate() {
            versamento.setDataScadenza(null);

            assertNull(dueDate());
        }

        private LocalDate dueDate() {
            return stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate();
        }
    }

    @Nested
    @DisplayName("creditor.pay_on_website (issue #32)")
    class PayOnWebsiteTests {

        @Test
        @DisplayName("Senza configurazione pay_on_website e' false")
        void payOnWebsiteFalseDiDefault() {
            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertEquals(Boolean.FALSE, notice.getCreditor().getPayOnWebsite());
            assertFalse(json(notice).get("creditor").get("pay_on_website").asBoolean());
        }

        @Test
        @DisplayName("Con govpay.stampe.pay-on-website=true pay_on_website e' true")
        void payOnWebsiteTrueDaConfigurazione() {
            stampeConfig.setPayOnWebsite(true);

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertEquals(Boolean.TRUE, notice.getCreditor().getPayOnWebsite());
            assertTrue(json(notice).get("creditor").get("pay_on_website").asBoolean());
        }
    }

    @Nested
    @DisplayName("first_logo come byte dell'immagine (issue #33)")
    class FirstLogoTests {

        private final byte[] immagine = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

        @Test
        @DisplayName("Il logo salvato come testo base64 arriva come byte dell'immagine")
        void logoDecodificatoDallaColonna() {
            byte[] inColonna = Base64.getEncoder().encodeToString(immagine).getBytes(StandardCharsets.UTF_8);
            when(dominioLogoRepository.findLogoByCodDominio("12345678901")).thenReturn(Optional.of(inColonna));

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertArrayEquals(immagine, notice.getFirstLogo());
            // In JSON: base64 dell'immagine, senza prefisso data:
            assertEquals(Base64.getEncoder().encodeToString(immagine), json(notice).get("first_logo").asString());
        }

        @Test
        @DisplayName("Il logo salvato come URI data arriva come byte dell'immagine")
        void logoDecodificatoDaUriData() {
            String uriData = "data:image/png;base64," + Base64.getEncoder().encodeToString(immagine);
            when(dominioLogoRepository.findLogoByCodDominio("12345678901"))
                    .thenReturn(Optional.of(uriData.getBytes(StandardCharsets.UTF_8)));

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertArrayEquals(immagine, notice.getFirstLogo());
        }

        @Test
        @DisplayName("Senza logo si usa il PNG segnaposto")
        void senzaLogoUsaSegnaposto() {
            when(dominioLogoRepository.findLogoByCodDominio("12345678901")).thenReturn(Optional.empty());

            PaymentNotice notice = stampeMapper.toPaymentNotice(versamento, null);

            assertEquals((byte) 0x89, notice.getFirstLogo()[0]);
            assertEquals('P', notice.getFirstLogo()[1]);
        }
    }

    private static JsonNode json(PaymentNotice notice) {
        JsonMapper mapper = JsonMapper.builder().build();
        return mapper.readTree(mapper.writeValueAsString(notice));
    }
}

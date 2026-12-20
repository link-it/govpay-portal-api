package it.govpay.portal.mapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.entity.Stazione;
import it.govpay.portal.model.LinguaSecondaria;
import it.govpay.portal.repository.DominioLogoRepository;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.support.PendenzeV3;
import it.govpay.stampe.client.model.Languages;
import it.govpay.stampe.client.model.PaymentNotice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class StampeMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Mock
    private DominioLogoRepository dominioLogoRepository;

    @Mock
    private DominioRepository dominioRepository;

    private final GovPayStampeClientConfig stampeConfig = new GovPayStampeClientConfig();

    private StampeMapper stampeMapper;

    private Dominio dominio;
    private Stazione stazione;
    private Pendenza versamento;
    private Debitore debitore;

    @BeforeEach
    void setUp() {
        stampeMapper = new StampeMapper(dominioLogoRepository, dominioRepository, stampeConfig, null);

        stazione = Stazione.builder()
                .id(1L)
                .codStazione("12345678901_01")
                .abilitato(true)
                .build();

        dominio = Dominio.builder()
                .id(PendenzeV3.ID_DOMINIO)
                .codDominio("12345678901")
                .ragioneSociale("Comune di Test")
                .stazione(stazione)
                .cbill("ABCDE")
                .build();

        lenient().when(dominioRepository.findById(PendenzeV3.ID_DOMINIO)).thenReturn(Optional.of(dominio));

        debitore = PendenzeV3.debitore("RSSMRA80A01H501U");
        versamento = PendenzeV3.pendenza(debitore, null);
        versamento.setNumeroAvviso("123456789012345678");
        versamento.setIuv("01234567890123456");
        versamento.setImporto(150.50);
        versamento.setCausaleVersamento("Pagamento TARI 2024");
        versamento.setDataScadenza(OffsetDateTime.of(2024, 12, 31, 23, 59, 0, 0, ZoneOffset.ofHours(1)));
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
            assertEquals(java.time.LocalDate.of(2024, 12, 31), notice.getFull().getDueDate());

            // Postal disabled
            assertFalse(notice.getPostal());
        }

        @Test
        @DisplayName("Dovrebbe gestire versamento senza indirizzo debitore")
        void shouldHandleVersamentoWithoutDebtorAddress() {
            debitore.setIndirizzo(null);
            debitore.setCivico(null);
            debitore.setLocalita(null);
            debitore.setCap(null);
            debitore.setProvincia(null);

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

    @Nested
    @DisplayName("Data «entro il» dell'avviso")
    class DataAvviso {

        /** Validita' 31/10, scadenza 30/09, opzione 31/12, creazione 10/01. */
        private void conTutteLeDate(String proprieta) {
            versamento.setProprieta(proprieta);
            versamento.setDataValidita(OffsetDateTime.of(2026, 10, 31, 12, 0, 0, 0, ZoneOffset.UTC));
            versamento.setDataScadenza(OffsetDateTime.of(2026, 9, 30, 12, 0, 0, 0, ZoneOffset.UTC));
            versamento.getOpzionePagamento().setDataScadenza(java.time.LocalDate.of(2026, 12, 31));
            versamento.setDataCreazione(OffsetDateTime.of(2026, 1, 10, 12, 0, 0, 0, ZoneOffset.UTC));
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', nullValues = "-", value = {
                "-                                                         | 2026-10-31",
                "{}                                                        | 2026-10-31",
                "{\"dataScandenzaAvviso\":\"2026-08-15\"}                  | 2026-08-15",
                "{\"dataScandenzaAvviso\":[2026,8,15]}                     | 2026-08-15",
                "{\"dataScandenzaAvviso\":\"2026-08-15T00:00:00+01:00\"}   | 2026-08-15",
                "{\"dataScandenzaAvviso\":1806444000000}                   | 2027-03-31",
                "{\"dataScandenzaAvviso\":\"2026-02-30\"}                  | 2026-10-31",
                "{\"nascondiDataScadenzaAvviso\":true}                     | -",
                "{\"nascondiDataScadenzaAvviso\":true,\"dataScandenzaAvviso\":\"2026-08-15\"} | -",
                "{\"nascondiDataScadenzaAvviso\":false,\"dataScandenzaAvviso\":\"2026-08-15\"} | 2026-08-15"
        })
        @DisplayName("La data stampata segue la precedenza delle proprieta'")
        void dueDateSegueLaPrecedenzaDelleProprieta(String proprieta, java.time.LocalDate atteso) {
            conTutteLeDate(proprieta);

            assertEquals(atteso, stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate());
        }

        @Test
        @DisplayName("Senza proprieta': validita', poi scadenza della pendenza, poi dell'opzione, poi i giorni")
        void dueDateScalaSullaPendenza() {
            conTutteLeDate(null);
            versamento.setDataValidita(null);
            assertEquals(java.time.LocalDate.of(2026, 9, 30),
                    stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate());

            versamento.setDataScadenza(null);
            assertEquals(java.time.LocalDate.of(2026, 12, 31),
                    stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate());

            versamento.getOpzionePagamento().setDataScadenza(null);
            assertNull(stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate());
            StampeMapper conGiorni = new StampeMapper(dominioLogoRepository, dominioRepository, stampeConfig, 10);
            assertEquals(java.time.LocalDate.of(2026, 1, 20),
                    conGiorni.toPaymentNotice(versamento, null).getFull().getDueDate());
            StampeMapper giorniNonValidi = new StampeMapper(dominioLogoRepository, dominioRepository, stampeConfig, 0);
            assertNull(giorniNonValidi.toPaymentNotice(versamento, null).getFull().getDueDate());
        }

        @Test
        @DisplayName("Le date sono nel fuso Europe/Rome")
        void dueDateENelFusoDiRoma() {
            versamento.setDataScadenza(OffsetDateTime.of(2026, 9, 30, 22, 30, 0, 0, ZoneOffset.UTC));

            assertEquals(java.time.LocalDate.of(2026, 10, 1),
                    stampeMapper.toPaymentNotice(versamento, null).getFull().getDueDate());
        }
    }

    private static JsonNode json(PaymentNotice notice) {
        JsonMapper mapper = JsonMapper.builder().build();
        return mapper.readTree(mapper.writeValueAsString(notice));
    }
}

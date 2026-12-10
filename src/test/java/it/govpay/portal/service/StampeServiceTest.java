package it.govpay.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.entity.Rpt;
import it.govpay.portal.lettura.LetturaPendenze;
import it.govpay.portal.mapper.StampeMapper;
import it.govpay.portal.metrics.NoopExternalCallMetricsRecorder;
import it.govpay.portal.model.LinguaSecondaria;
import it.govpay.portal.repository.RicevutaPortaleRepository;
import it.govpay.portal.ricevuta.RicevutaPdfPayloadMapper;
import it.govpay.portal.support.PendenzeV3;
import it.govpay.stampe.client.api.PaymentNoticeApi;
import it.govpay.stampe.client.api.ReceiptApi;
import it.govpay.stampe.client.model.PaymentNotice;
import it.govpay.stampe.client.model.Receipt;

@ExtendWith(MockitoExtension.class)
class StampeServiceTest {

    @Mock
    private LetturaPendenze letturaPendenze;

    @Mock
    private RicevutaPortaleRepository ricevutaRepository;

    @Mock
    private PaymentNoticeApi paymentNoticeApi;

    @Mock
    private ReceiptApi receiptApi;

    @Mock
    private StampeMapper stampeMapper;

    @Mock
    private RicevutaPdfPayloadMapper ricevutaPdfPayloadMapper;

    private StampeService stampeService;

    private Pendenza versamento;
    private Rpt rpt;
    private PaymentNotice paymentNotice;
    private Receipt receipt;

    @BeforeEach
    void setUp() {
        stampeService = new StampeService(letturaPendenze, ricevutaRepository, paymentNoticeApi, receiptApi,
                stampeMapper, ricevutaPdfPayloadMapper, new NoopExternalCallMetricsRecorder());

        versamento = PendenzeV3.pendenza();
        versamento.setId(1L);

        rpt = rpt(1L, "SANP_240");

        paymentNotice = new PaymentNotice();
        receipt = new Receipt();
    }

    @Nested
    @DisplayName("generateAvvisoPdf Tests")
    class GenerateAvvisoPdfTests {

        @Test
        @DisplayName("Dovrebbe generare PDF avviso con successo")
        void shouldGenerateAvvisoPdfSuccessfully() {
            byte[] pdfContent = "PDF content".getBytes();

            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(stampeMapper.toPaymentNotice(eq(versamento), any()))
                    .thenReturn(paymentNotice);
            when(paymentNoticeApi.createPaymentNotice(paymentNotice))
                    .thenReturn(pdfContent);

            Optional<byte[]> result = stampeService.generateAvvisoPdf("12345678901", "123456789012345678", null);

            assertTrue(result.isPresent());
            assertArrayEquals(pdfContent, result.get());

            verify(letturaPendenze).perNumeroAvviso("12345678901", "123456789012345678");
            verify(stampeMapper).toPaymentNotice(versamento, null);
            verify(paymentNoticeApi).createPaymentNotice(paymentNotice);
        }

        @Test
        @DisplayName("Dovrebbe generare PDF avviso con lingua secondaria")
        void shouldGenerateAvvisoPdfWithSecondLanguage() {
            byte[] pdfContent = "Bilingual PDF".getBytes();

            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(stampeMapper.toPaymentNotice(versamento, LinguaSecondaria.EN))
                    .thenReturn(paymentNotice);
            when(paymentNoticeApi.createPaymentNotice(paymentNotice))
                    .thenReturn(pdfContent);

            Optional<byte[]> result = stampeService.generateAvvisoPdf("12345678901", "123456789012345678", LinguaSecondaria.EN);

            assertTrue(result.isPresent());
            verify(stampeMapper).toPaymentNotice(versamento, LinguaSecondaria.EN);
        }

        @Test
        @DisplayName("Dovrebbe restituire empty quando versamento non trovato")
        void shouldReturnEmptyWhenVersamentoNotFound() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "999999999999999999"))
                    .thenReturn(Optional.empty());

            Optional<byte[]> result = stampeService.generateAvvisoPdf("12345678901", "999999999999999999", null);

            assertTrue(result.isEmpty());
            verify(paymentNoticeApi, never()).createPaymentNotice(any());
        }

        @Test
        @DisplayName("Dovrebbe restituire empty quando si verifica un errore nella generazione")
        void shouldReturnEmptyWhenGenerationFails() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(stampeMapper.toPaymentNotice(eq(versamento), any()))
                    .thenReturn(paymentNotice);
            when(paymentNoticeApi.createPaymentNotice(paymentNotice))
                    .thenThrow(new RuntimeException("API Error"));

            Optional<byte[]> result = stampeService.generateAvvisoPdf("12345678901", "123456789012345678", null);

            // Optional.map() con funzione che ritorna null produce Optional.empty()
            assertTrue(result.isEmpty());
        }
    }

    @Nested
    @DisplayName("generateRicevutaPdf Tests")
    class GenerateRicevutaPdfTests {

        @Test
        @DisplayName("Dovrebbe generare PDF ricevuta con successo con RPT")
        void shouldGenerateRicevutaPdfSuccessfullyWithRpt() {
            byte[] pdfContent = "Receipt PDF".getBytes();

            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L))
                    .thenReturn(Optional.of(rpt));
            when(ricevutaPdfPayloadMapper.toReceipt(rpt, versamento))
                    .thenReturn(receipt);
            when(receiptApi.createReceipt(receipt))
                    .thenReturn(pdfContent);

            Optional<byte[]> result = stampeService.generateRicevutaPdf("12345678901", "123456789012345678");

            assertTrue(result.isPresent());
            assertArrayEquals(pdfContent, result.get());

            verify(ricevutaRepository).findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L);
            verify(ricevutaPdfPayloadMapper).toReceipt(rpt, versamento);
            verify(receiptApi).createReceipt(receipt);
        }

        @Test
        @DisplayName("Dovrebbe restituire empty senza chiamare il mapper quando non esiste una RPT")
        void shouldReturnEmptyWithoutCallingMapperWhenNoRpt() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L))
                    .thenReturn(Optional.empty());

            Optional<byte[]> result = stampeService.generateRicevutaPdf("12345678901", "123456789012345678");

            assertTrue(result.isEmpty());
            verify(ricevutaPdfPayloadMapper, never()).toReceipt(any(), any());
            verify(receiptApi, never()).createReceipt(any());
        }

        @Test
        @DisplayName("Dovrebbe restituire RPT più recente quando ce ne sono multiple")
        void shouldReturnMostRecentRptWhenMultipleExist() {
            byte[] pdfContent = "Receipt PDF".getBytes();

            Rpt recentRpt = rpt(2L, "SANP_321_V2");

            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L))
                    .thenReturn(Optional.of(recentRpt));
            when(ricevutaPdfPayloadMapper.toReceipt(recentRpt, versamento))
                    .thenReturn(receipt);
            when(receiptApi.createReceipt(receipt))
                    .thenReturn(pdfContent);

            Optional<byte[]> result = stampeService.generateRicevutaPdf("12345678901", "123456789012345678");

            assertTrue(result.isPresent());
            verify(ricevutaPdfPayloadMapper).toReceipt(recentRpt, versamento);
        }

        @Test
        @DisplayName("Dovrebbe restituire empty quando versamento non trovato")
        void shouldReturnEmptyWhenVersamentoNotFound() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "999999999999999999"))
                    .thenReturn(Optional.empty());

            Optional<byte[]> result = stampeService.generateRicevutaPdf("12345678901", "999999999999999999");

            assertTrue(result.isEmpty());
            verify(receiptApi, never()).createReceipt(any());
        }

        @Test
        @DisplayName("Dovrebbe propagare BadGatewayException se la comunicazione con govpay-stampe fallisce, non restituire empty")
        void shouldThrowBadGatewayExceptionWhenStampeCommunicationFails() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L))
                    .thenReturn(Optional.of(rpt));
            when(ricevutaPdfPayloadMapper.toReceipt(rpt, versamento))
                    .thenReturn(receipt);
            when(receiptApi.createReceipt(receipt))
                    .thenThrow(new org.springframework.web.client.ResourceAccessException("Connection refused"));

            assertThrows(it.govpay.portal.exception.BadGatewayException.class,
                    () -> stampeService.generateRicevutaPdf("12345678901", "123456789012345678"));
        }

        @Test
        @DisplayName("Dovrebbe propagare l'errore di conversione dell'XML storico, non restituire empty")
        void shouldPropagateConversionErrorWithoutReturningEmpty() {
            when(letturaPendenze.perNumeroAvviso("12345678901", "123456789012345678"))
                    .thenReturn(Optional.of(versamento));
            when(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(1L))
                    .thenReturn(Optional.of(rpt));
            when(ricevutaPdfPayloadMapper.toReceipt(rpt, versamento))
                    .thenThrow(new it.govpay.portal.ricevuta.pagopa.RptRtConversionException("XML malformato"));

            assertThrows(it.govpay.portal.ricevuta.pagopa.RptRtConversionException.class,
                    () -> stampeService.generateRicevutaPdf("12345678901", "123456789012345678"));

            verify(receiptApi, never()).createReceipt(any());
        }
    }

    private static Rpt rpt(Long id, String versione) {
        Rpt r = new Rpt();
        r.setId(id);
        r.setIdVersamento(1L);
        r.setIuv("01234567890123456");
        r.setIur("CCP00" + id);
        r.setCodDominio("12345678901");
        r.setVersione(versione);
        r.setDataMsgRicevuta(OffsetDateTime.now());
        return r;
    }
}

# Release Notes

## 2.0.2 — 2026-12-20

Rilascio correttivo della linea 2.0 per GovPay 3.10: il cookie di sessione del portale si puo' rinominare, per pubblicare portale e console sullo stesso host senza che le sessioni si sovrascrivano.

### Correzioni — Cookie di sessione configurabile (#67)

- Il servizio risponde alla radice del contesto e il reverse proxy aggiunge il prefisso, quindi il cookie `JSESSIONID` ha `Path=/`. Con govpay-console-api (o un'altra applicazione con `JSESSIONID`) sullo stesso host le due sessioni si sovrascrivevano a ogni login, con risposte `401` o `403`.
- Nome, path e dominio del cookie si impostano con `server.servlet.session.cookie.name|path|domain` (es. `SERVER_SERVLET_SESSION_COOKIE_NAME=GOVPAY_PORTAL_SESSIONID`) e valgono anche nel deploy war su Tomcat esterno.
- Il logout rimuove il cookie con il nome, il path e il dominio effettivi; prima rimuoveva sempre `JSESSIONID`, con il path `<context>/` invece di `<context>`.
- Il cookie che il logout usa per la cancellazione e' `Secure` se lo e' il cookie di sessione (`server.servlet.session.cookie.secure`, per esempio dietro un proxy che termina il TLS) o se la richiesta e' HTTPS.

### Compatibilita'

- Nessuna modifica di API, database o dipendenze: parent `govpay-bom` `2.0.6` (Spring Boot `4.1.3`), `govpay-common` `2.0.5`, GovPay core 3.10.x.
- Il nome di default resta `JSESSIONID`.

### Migrazione

- Nessuna azione obbligatoria. Con portale e console sullo stesso host conviene dare a ciascuno un nome proprio (es. `GOVPAY_PORTAL_SESSIONID` e, per la console, `SESSION_COOKIE_NAME=GOVPAY_CONSOLE_SESSIONID`); con piu' nodi l'affinita' di sessione del proxy va impostata sul nuovo nome.

### Build

- Pipeline: la versione del pom e quelle del plugin OWASP si leggono da file, cosi' un errore di Maven compare nel log.
- Gli script della pipeline (`.github`) sono esclusi dall'analisi Sonar.

## 2.0.1 — 2026-12-11

Rilascio correttivo della linea 2.0 per GovPay 3.10. Il portale si allinea al core 3.10.0: data di pubblicazione delle pendenze, causale in chiaro, date in ora Europe/Rome e stampe di avvisi e ricevute come nel core. Da installare con il core 3.10.0 o dopo la sua patch del database.

### Novita' — Data di pubblicazione delle pendenze (#40, #63)

- Prima della data di pubblicazione (link-it/govpay#914) la pendenza non esiste per il portale: e' esclusa dagli elenchi del debitore, e lettura per numero avviso, avviso e ricevuta (anche PDF) rispondono 404.
- Il filtro sta nelle query sul database (`versamenti.data_pubblicazione`, ora Europe/Rome) e vale anche per il controllo di sessione con UUID.

### Novita' — Stampe di avvisi e ricevute

- Ricevuta PDF costruita dall'XML della RT, non dai dati correnti della pendenza.
- Loghi di avviso e ricevuta passati come byte dell'immagine (#33).
- `creditor.pay_on_website` dell'avviso da configurazione (#32).
- Data di scadenza dell'avviso con la precedenza del core: `nascondiDataScadenzaAvviso`, `dataScandenzaAvviso`, `dataValidita`, `dataScadenza` (#44).
- Avviso bilingue: l'oggetto del pagamento nella seconda lingua e' la causale tradotta (`proprieta.linguaSecondariaCausale`). Senza causale tradotta l'avviso si stampa solo in italiano. Passate anche le informative sull'importo (#59).

### Novita' — Trasformazioni FreeMarker (#43)

- Classe di compatibilita' `it.govpay.core.utils.rawutils.JSONUtils` per i template scritti per GovPay 3.x. Un template che richiama una classe non disponibile produce un errore che nomina la classe.

### Novita' — Osservabilita'

- Metriche Prometheus: percentili delle richieste HTTP, bucket SLO vicini alla soglia pagoPA di 2 secondi, metriche delle chiamate a API Pendenze e Stampe (#14).
- Transaction ID e Correlation ID nei log e negli header di risposta, con propagazione del correlation id alle chiamate verso il core (BP-LOG-3).
- Livelli di log modificabili a runtime dalla console, tramite la tabella `configurazione` (BP-LOG-1).

### Correzioni — Pendenze e ricevute

- Causale del versamento letta in chiaro, senza decodifica (#52): richiede la conversione della colonna fatta dalla patch 3.10.0 del core (link-it/govpay#929).
- Data dell'operazione delle ricevute in ora Europe/Rome: prima era in avanti di 1 ora, 2 con l'ora legale (#47).
- Isolamento delle transazioni `READ_COMMITTED`, come il core (#45).

### Correzioni — API e sicurezza

- Cookie `XSRF-TOKEN` e `JSESSIONID` con `SameSite=Lax` (#34).
- Errori del client: 405, 415 e 400 invece di 503; path non mappati: 404 invece di 503.
- Actuator: l'endpoint `loggers` non e' piu' esposto sulla porta di management; restano `health` e `prometheus`.
- Entrypoint Docker: le password non vengono piu' scritte in chiaro nel log di debug.
- OpenAPI: server senza il prefisso `/govpay-portal-api/v1`.
- Il contesto parte anche con le anagrafiche nuove di govpay-common; senza connettore GDE il log non riporta piu' un ERROR a ogni richiesta.

### Compatibilita'

- GovPay core **3.10.0**: serve lo schema della patch 3.10.0 (colonna `versamenti.data_pubblicazione` e causale convertita in chiaro). Non usare questa versione su un database non aggiornato.
- Parent `govpay-bom` `2.0.0` → `2.0.6` (Spring Boot `4.1.3`), `govpay-common` `2.0.0` → `2.0.5`.
- Build con Java 21; immagine Docker con runtime JDK 25.

### Migrazione

- La variabile `SPRING_DATASOURCE_HIKARI_CONNECTION_TIMEOUT` diventa `SPRING_DATASOURCE_HIKARI_CONNECTIONTIMEOUT`: con il trattino basso l'avvio fallisce con "The configuration of the pool is sealed once started". Lo stesso vale per le altre `spring.datasource.hikari.connection-*`.
- Il prefisso `/govpay-portal-api/v1` non e' piu' nei server OpenAPI: se serve, lo aggiunge il reverse proxy.
- Chi usava l'endpoint actuator `loggers` cambia i livelli di log dalla console.
- Nel deploy war su Tomcat esterno, `SameSite` del cookie di sessione si configura nel container (`<CookieProcessor sameSiteCookies="lax"/>` in `context.xml`).

### Docker

- Scansione dell'immagine con Trivy (blocca con vulnerabilita' CRITICAL e HIGH correggibili) e Grype, con report e SBOM allegati alla release (#25).
- Immagine ridotta: solo `bash` e `tzdata` oltre alla base. Rimosse le variabili `LOGGING_DIRECTORYPATH` e `LOGGING_FILEPREFIX`, non usate.
- Immagine di sviluppo `linkitaly/govpay-portal-api-dev` per le SNAPSHOT, separata da quella dei rilasci.

## 2.0.0 — 2026-07-07

Migrazione dello stack a **Spring Boot 4.1 / Spring Framework 7 / Jackson 3**, in linea
con il resto dell'ecosistema GovPay (`govpay-bom` e `govpay-common` sono alla release
`2.0.0`).

### Build / Dipendenze

- Parent `govpay-bom` `1.1.4` → `2.0.0` (Spring Boot `4.1.0`, Spring Framework
  `7.0.8`, Spring Data `2026.0.0`, Hibernate 7, Jackson `3.1.4`, springdoc `3.0.3`,
  swagger-ui `5.32.6`). Versione progetto e `govpay-common` → `2.0.0`.
- Rimossi gli override ora gestiti dal BOM: `springdoc-openapi.version`,
  `swagger-annotations.version` e `openapi.tool.codegen.version` (ereditato a `7.23.0`,
  che genera client compatibili con Spring 7).
- Aggiunte dipendenze: `spring-boot-restclient` (nuovo modulo per `RestTemplateBuilder`);
  per i test `spring-boot-webmvc-test` (slice `@AutoConfigureMockMvc`) e
  `spring-boot-data-jpa-test` (slice `@DataJpaTest` / `TestEntityManager`).

### Refactor — Jackson 3

- Migrazione da `com.fasterxml.jackson.databind/core/datatype` a `tools.jackson`. Le
  annotazioni (`com.fasterxml.jackson.annotation.*`) restano invariate.
- L'`ObjectMapper` di Jackson 3 è immutabile: la configurazione globale è ora applicata
  via `JsonMapperBuilderCustomizer` (`JacksonConfig`) invece che con un bean `@Primary`,
  così si applica al mapper effettivamente usato dai message converter HTTP. I mapper
  creati manualmente usano `JsonMapper.builder()`.
- Feature migrate a `EnumFeature` / `DateTimeFeature`; `JsonProcessingException` →
  `tools.jackson.core.JacksonException`; `TextNode` → `StringNode`. Supporto `java.time`
  nativo in Jackson 3 (rimosso `JavaTimeModule` / `jackson-datatype-jsr310`).
- `GovPayClientConfig`: il `RestTemplate` dei client generati usa ora
  `JacksonJsonHttpMessageConverter` (Spring 7) con un `JsonMapper` configurato.
- L'esclusione dei null nelle risposte resta governata da
  `spring.jackson.default-property-inclusion=non_null` (coerente col default di Jackson 3).

### Refactor — Spring Framework 7 / Spring Security 7 / Spring Boot 4

- `AntPathRequestMatcher` (rimosso in Security 7) → `PathPatternRequestMatcher`
  (`SecurityConfig`, `HardeningRequestMatcher`).
- Package relocati di Spring Boot 4: `JpaRepositoriesAutoConfiguration` →
  `DataJpaRepositoriesAutoConfiguration`, `UserDetailsServiceAutoConfiguration` e
  `RestTemplateBuilder` nei nuovi moduli dedicati.
- `StampeMapper`: adeguato ai nuovi nomi delle costanti enum `ReceiptVersion`
  (`SANP_240`, `SANP_240_V2`, `SANP_230`) prodotte dal nuovo OpenAPI Generator.

### Test

- Allineati a Jackson 3 (`JsonMapper`, `EnumFeature`/`DateTimeFeature`) e ai nuovi slice
  di test di Spring Boot 4; `@MockBean` → `@MockitoBean`.
- `SecurityConfigTest`: la verifica di accesso pubblico alla Swagger UI usa ora l'entry
  point canonico `/swagger-ui.html` (redirect `3xx`); lo static asset
  `/swagger-ui/index.html` è servito dal container reale e non risolvibile sotto MockMvc
  con springdoc 3.x.
- Suite completa verde: **687 test**.

### Pipeline

- `maven.yml`: chiave cache OWASP version-aware (include `owasp.plugin.version` dal pom,
  così un bump del plugin invalida la cache evitando incompatibilità di schema del DB NVD).
- `refresh-owasp-db.yml`: allineato a `govpay-common` / `govpay-gde-api`.

## 1.1.12 — 2026-05-06

### API

- La lista dei tipi pendenza per il pagamento via portale (`GET /domini/{idDominio}/tipiPendenza`) ora esclude i tipi con `pagAbilitato` `false` o `null`. Il filtro è stato aggiunto nella query JPQL `findByDominioIdAndAbilitatoWithFormPortale` (issue #9).

### Bug Fix

- `CreaPendenzaService`: il tentativo di creare una pendenza per un tipo con `pagAbilitato` non `true` ora restituisce `HTTP 422 Unprocessable Entity` (`UnprocessableEntityException`) invece di `400 Bad Request`, conforme a RFC 9110 §15.5.21 (richiesta sintatticamente valida ma non processabile per vincoli di business).

### Build / Dipendenze

- Aggiornato parent `govpay-bom` da `1.1.2` → `1.1.4`.
- Aggiornato `govpay-common` da `1.0.0` → `1.1.2`.
- Avanzata versione progetto a `1.1.12`.

### Refactor

- `GdeService` allineato al nuovo contratto di `AbstractGdeService`: aggiunto override del metodo astratto `getConfigurazioneComponente(ComponenteEvento, Giornale)` (mappa la componente sul ramo corrispondente di `Giornale`, allineato al pattern già adottato in `govpay-fdr-batch`).

### Security

- Aggiunte suppression per `CVE-2026-22747` (false positive su Spring Security `6.5.10`; la CVE riguarda solo le versioni `7.0.0`–`7.0.4`):
  - OWASP Dependency-Check: `src/main/resources/owasp/falsePositives/CVE-2026-22747.xml`.
  - OSV-Scanner: `osv-scanner.toml` in root.

### Test

- `CreaPendenzaServiceTest`: aggiornato al nuovo tipo di eccezione (`UnprocessableEntityException`).
- `PendenzeControllerIntegrationTest.testCreaPendenza_PagamentoNonAbilitato`: ora attende `HTTP 422` invece di `400`.
- `TipoVersamentoDominioRepositoryTest`: aggiunto test che verifica l'esclusione dei tipi con `pagAbilitato` `false` o `null` dal listing.
- `AnagraficaServiceTest`: aggiornato con `pagAbilitato`.

### Pipeline (precedenti su questa milestone)

- Unificati i report della GitHub Release in un unico ZIP `release-reports-${tag}.zip`, allineando la pipeline a `govpay-fdr-batch`.
- Migliorata la gestione della cache OWASP Dependency-Check (chiave basata su data, skip `autoUpdate` NVD su cache-hit, nuovo workflow `refresh-owasp-db.yml` schedulato notturno). Aggiornate `actions/upload-artifact` e `download-artifact` a `v7`.
- Aggiunto job `osv-scan` nella pipeline GitHub Actions, allineato a `govpay-fdr-batch`.

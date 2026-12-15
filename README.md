# Booking Demo · prenotazione di sale, campi e studi

Un sistema di prenotazione risorse completo e funzionante, pensato come demo per coworking, centri sportivi,
studi e sale eventi: i clienti scelgono uno slot libero e prenotano in un clic, la reception gestisce il calendario
del giorno e approva le richieste, la direzione controlla l'occupazione.

**Stack:** Java 21 · Spring Boot 4 · Spring Security (JWT, resource server) · Spring Data JPA / Hibernate · H2 · JavaScript senza framework · JUnit 5 + MockMvc · Docker · GitHub Actions

![Prenotazione di uno slot](docs/screenshots/prenotazione.png)

## Prova la demo

**👉 [Apri la demo online](https://booking-demo-i1q4.onrender.com/)**: ospitata sul piano gratuito di Render, dopo un periodo senza visite si sospende e la prima apertura può richiedere circa un minuto.

Nella pagina di accesso basta un clic su uno dei tre profili. La password di tutti gli utenti demo è `Demo123!`.

| Profilo | Email | Cosa può fare |
|---|---|---|
| Cliente | `cliente@demo.it` | Sceglie una risorsa, prenota uno slot libero, annulla, scarica il file .ics, legge le email ricevute |
| Reception | `reception@demo.it` | Calendario del giorno di tutte le risorse, approvazione o rifiuto delle richieste, disdette, elenco con filtri, dashboard |
| Amministratore | `admin@demo.it` | Tutto quello che fa la reception, più orari e regole delle risorse, utenti, email inviate e ripristino dei dati |

I dati tornano allo stato iniziale **ogni notte alle 03:00** (ora italiana). Le prenotazioni di esempio coprono
tre settimane prima e due dopo il giorno del ripristino, quindi il calendario è sempre "vivo". Il centro
"Hub Partenope", le persone e le aziende sono di fantasia.

**Le email non vengono inviate davvero:** la demo salva il messaggio e lo mostra nella sezione "Email ricevute"
del cliente (e "Email inviate" dell'amministratore). In produzione `Mailer` userebbe SMTP o un servizio transazionale.

## Funzionalità

- **Sei risorse** di tre tipi (sale riunioni, campi da padel, studio podcast), ognuna con le sue regole: orari e giorni di apertura, durata dello slot (30, 60 o 90 minuti), durata minima e massima, capienza, tariffa oraria
- **Calendario a slot** settimanale con disponibilità in tempo reale: libero, occupato, tuo, passato
- **Conferma immediata o su approvazione**: l'auditorium richiede l'ok della reception, le altre risorse si confermano subito
- **Nessuna doppia prenotazione**, nemmeno con richieste simultanee (vedi "Scelte principali")
- **Regole di prenotazione**: niente passato, al massimo 30 giorni in anticipo, al massimo 5 prenotazioni future per cliente, disdetta del cliente fino a 2 ore prima (la reception può sempre annullare)
- **Email di conferma, rifiuto e disdetta** (simulate) con la nota della reception, e file **.ics** per Google Calendar, Outlook e Apple Calendar
- **Calendario della reception**: tutte le risorse in una vista a linea del tempo, con le richieste in attesa evidenziate e la linea dell'ora corrente
- **Dashboard**: prenotazioni di oggi, richieste in attesa, occupazione e incasso previsto dei prossimi 7 giorni, tasso di disdetta, andamento degli ultimi 14 giorni, fasce orarie più richieste
- **Amministrazione**: orari, giorni, durata massima, approvazione, tariffa e attivazione delle risorse; ruoli e attivazione degli utenti
- **API REST documentata** con Swagger su `/swagger`, health check su `/health`

| Calendario della reception | Dashboard |
|---|---|
| ![Calendario](docs/screenshots/calendario-reception.png) | ![Dashboard](docs/screenshots/dashboard.png) |

| Email simulate | Accesso |
|---|---|
| ![Email](docs/screenshots/email-simulate.png) | ![Accesso](docs/screenshots/login.png) |

## Architettura

```mermaid
flowchart LR
  B[Browser<br/>SPA JavaScript] -- "JSON + JWT" --> API
  subgraph API[Spring Boot 4]
    C[Controller REST<br/>validazione + ProblemDetail] --> S[Servizi<br/>Booking, Availability, Dashboard, Admin]
    S --> D[(JPA / Hibernate<br/>H2)]
    S --> M[Mailer<br/>email simulate]
    R[NightlyReset<br/>@Scheduled 03:00] --> D
  end
```

```
src/main/java/com/cirotafuri/booking
├── domain/     entità JPA (Space, Booking, AppUser, EmailMessage) ed enum
├── repo/       repository Spring Data, query di sovrapposizione e lock
├── service/    regole di prenotazione, disponibilità, approvazioni, dashboard, dati di esempio, reset notturno
├── web/        controller REST, DTO, gestione degli errori
└── config/     sicurezza (JWT, header, CORS), limiti di frequenza, orologio
src/main/resources/static   frontend (HTML, CSS e JavaScript senza dipendenze)
src/test/java               test di integrazione con MockMvc
```

Scelte principali:

- **Doppie prenotazioni impossibili.** `BookingService.create` blocca la riga della risorsa (`SELECT … FOR UPDATE`, `@Lock(PESSIMISTIC_WRITE)`) prima del controllo di sovrapposizione: due richieste contemporanee per lo stesso slot vengono serializzate e solo la prima passa. Un test lancia le richieste in parallelo da più thread e verifica che ne venga salvata una sola.
- **Regole nel dominio, non nel frontend.** `BookingRules` controlla griglia degli slot, orari, giorni, durata, capienza e orizzonte: il calendario del browser è solo una comodità.
- **Privacy tra clienti.** La disponibilità dice solo "libero", "occupato" o "tuo", mai chi ha prenotato; un cliente che chiede una prenotazione altrui riceve 404.
- **Errori come ProblemDetail** (RFC 9457) con messaggi in italiano: 409 per lo slot appena occupato, 422 per una regola violata.
- **`Clock` iniettato ovunque**, così regole, disdette, dati di esempio e reset sono testabili a una data fissa.
- **H2** perché la demo non ha bisogno di un server di database. Passare a PostgreSQL richiede solo il driver e l'URL di connessione.

## Avvio in locale

Con Java 21 e Maven:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
# http://localhost:8080  ·  API: http://localhost:8080/swagger
```

Con Docker:

```bash
export JWT_KEY=$(openssl rand -base64 48)
docker compose up --build
# http://localhost:8080
```

Test:

```bash
mvn verify
```

## Configurazione

| Variabile | Default | Note |
|---|---|---|
| `JWT_KEY` | chiave di sviluppo | **Obbligatoria** fuori dai profili `dev` e `test`: con la chiave del repository l'app non parte. Almeno 32 caratteri casuali |
| `SPRING_PROFILES_ACTIVE` | nessuno (`prod` nel Dockerfile) | Con `prod` l'IP reale del client si legge da `X-Forwarded-For`, solo se la richiesta arriva dal proxy della piattaforma |
| `DB_URL` | H2 in memoria | Nel container: `jdbc:h2:file:/app/data/booking` |
| `APP_DEMO_NIGHTLYRESET` | `true` | Ripristino notturno dei dati di esempio |

## Pubblicazione online

L'immagine Docker gira su qualunque servizio che esegue container. Il database si ricrea da solo all'avvio,
quindi un disco non persistente va bene per una demo.

- **Render (gratuito, consigliato):** *New → Blueprint* e scegliere il repository: `render.yaml` crea il servizio Docker sul piano free e genera da solo una `JWT_KEY` casuale. Dopo 15 minuti senza visite il servizio si sospende e la prima apertura richiede circa un minuto.
- **Fly.io:** `fly launch` (rileva il Dockerfile), poi `fly secrets set JWT_KEY=...`.
- **Azure App Service / AWS App Runner:** immagine del container con la variabile `JWT_KEY` nelle impostazioni.

## Sicurezza

- **JWT** firmati HS256 con algoritmo, emittente e destinatario verificati; la chiave di sviluppo è rifiutata fuori da `dev` e `test`.
- **Token revocati subito:** a ogni richiesta si verifica che l'utente esista, sia attivo e abbia ancora lo stesso ruolo.
- **Password** con BCrypt; login con tempi costanti anche per email inesistenti e lo stesso messaggio d'errore.
- **Autorizzazione per ruolo e per proprietà**: un cliente vede e modifica solo le proprie prenotazioni (404 sulle altre).
- **Account demo protetti**: nella demo pubblica non si possono disattivare né declassare.
- **Rate limiting** per IP: login 10/min, scritture 60/min, reset della demo 3 ogni 10 minuti.
- **Validazione** di tutti gli input (Bean Validation, enum solo come stringhe), body massimo 64 KB, intervalli di date limitati.
- **Header di sicurezza**: Content-Security-Policy senza script inline, `frame-ancestors 'none'`, `nosniff`, `no-referrer`, HSTS su HTTPS; risposte API non cacheabili. CORS aperto solo su `/health` e solo per il sito del portfolio.
- **Frontend** che esegue l'escape di ogni dato prima di inserirlo nella pagina.
- **Container** eseguito come utente non root; la CI fallisce se una dipendenza, anche transitiva, ha vulnerabilità note (OSV-Scanner), e Dependabot propone gli aggiornamenti.

## Licenza

MIT

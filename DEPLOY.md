# Testdeployment op een VPS

Docker Compose met Caddy (automatische HTTPS) voor `test.jouwdomein.nl`. De hele site zit achter
een wachtwoord, behalve `POST /api/stripe/webhook` (die is beveiligd met de Stripe-handtekening).
Alleen Caddy publiceert poort 80 en 443; database, backend en nginx zijn niet van buitenaf bereikbaar.

## 1. A-record bij Strato

1. Log in bij Strato → **Domains** → je domein → **DNS-instellingen** (Subdomeinen / A-record).
2. Maak een **A-record** voor host `test` met het IPv4-adres van de VPS.
3. Heeft de VPS geen IPv6? Verwijder dan een bestaand **AAAA-record** voor `test`, anders probeert
   Let's Encrypt het via IPv6 en mislukt de certificaataanvraag.
4. Wacht tot het record actief is (minuten tot enkele uren):
   ```bash
   dig +short test.jouwdomein.nl   # moet het IP van de VPS tonen
   ```

## 2. Server voorbereiden

```bash
curl -fsSL https://get.docker.com | sh
sudo ufw allow OpenSSH && sudo ufw allow 80/tcp && sudo ufw allow 443/tcp && sudo ufw enable
```

## 3. Project neerzetten

```bash
git clone <repo-url> wendy-arthouse && cd wendy-arthouse
cp .env.example .env
nano .env        # alle waarden invullen; `.env` staat in .gitignore en gaat nooit in git
```

Handige waarden:

```bash
# Wachtwoordhash voor BASIC_AUTH_HASH (vraagt om het wachtwoord, zet het resultaat tussen '...')
docker run --rm -it caddy:2 caddy hash-password

# JWT_SECRET
openssl rand -base64 64 | tr -d '\n'
```

Gebruik in `.env` Stripe **testsleutels** (`sk_test_…`, `pk_test_…`) en zet `SITE_DOMAIN` en
`CORS_ALLOWED_ORIGIN` (`https://test.jouwdomein.nl`) op je echte testdomein.
`STRIPE_WEBHOOK_SECRET` vul je in bij stap 5; tot die tijd mag er een tijdelijke waarde staan
(wel in de vorm `whsec_…`, anders start de backend niet).

### Startcontroles

Compose en de backend weigeren te starten bij een onvolledige of onveilige `.env`. De melding noemt
de variabele, nooit de waarde. De backend controleert onder meer:

- `ADMIN_PASSWORD`: niet leeg, minimaal 12 tekens en geen voorbeeldwaarde (zoals `jouw_veilige_wachtwoord`).
- `JWT_SECRET`: geldige base64, minimaal 32 bytes, geen voorbeeldwaarde.
- `STRIPE_SECRET_KEY` (`sk_…`), `STRIPE_WEBHOOK_SECRET` (`whsec_…`) en `STRIPE_PAYMENT_METHOD_CONFIGURATION` (`pmc_…`):
  aanwezig en geen voorbeeldwaarde.
- `DB_PASSWORD`: geen voorbeeldwaarde.

Compose weigert daarnaast elke variabele uit `.env.example` die ontbreekt of leeg is.

### Demomodus

Zet `DEMO_MODE=true` in `.env` voor een openbare demo en voer `docker compose up -d` uit (de frontend hoeft
niet opnieuw gebouwd). Dan:

- toont elke pagina de banner "Demo: je kunt hier niets echt kopen";
- staat er bij het afrekenen een hint met testkaart `4242 4242 4242 4242`;
- **weigert de backend te starten met een live Stripe-sleutel** (alleen `sk_test_…` of `rk_test_…`);
- stuurt Caddy `X-Robots-Tag: noindex, nofollow` mee (ook op de wachtwoordpagina) en serveert `/robots.txt` met `Disallow: /`.

Gebruik in de demo ook een `pk_test_…`-sleutel voor `VITE_STRIPE_PUBLISHABLE_KEY`: die wordt bij het bouwen
van de frontend vastgelegd en niet door de backend gecontroleerd.

## 4. Starten

```bash
docker compose up -d --build
docker compose logs -f caddy     # wacht op "certificate obtained successfully"
```

Controle:

```bash
curl -i https://test.jouwdomein.nl/                           # 401 (wachtwoord nodig)
curl -i -X POST https://test.jouwdomein.nl/api/stripe/webhook # 400 (geen 401): bereikbaar, maar geen geldige handtekening
```

## 5. Stripe-testwebhook

1. Stripe dashboard in **testmodus** → **Developers → Webhooks → Add endpoint**.
2. URL: `https://test.jouwdomein.nl/api/stripe/webhook`
3. Events: `payment_intent.succeeded` en `payment_intent.canceled`.
4. Kopieer de **Signing secret** (`whsec_…`) naar `STRIPE_WEBHOOK_SECRET` in `.env` en herstart de backend:
   ```bash
   docker compose up -d backend
   ```
5. Test een bestelling met kaart `4242 4242 4242 4242` (willekeurige toekomstige datum en cvc).
   Onder het endpoint in Stripe zie je bij **Event deliveries** of de webhook `200` kreeg.

## Updaten en problemen

```bash
git pull && docker compose up -d --build
docker compose logs -f backend    # webhook- en bestelfouten
docker compose logs -f caddy      # certificaat en toegang
```

- Wijzig je `VITE_STRIPE_PUBLISHABLE_KEY`, dan moet de frontend opnieuw gebouwd worden (`--build`).
- Verwijder het volume `caddy_data` niet: daar staan de certificaten (Let's Encrypt heeft limieten).
- Certificaat lukt niet? Controleer het A-record (en AAAA), en of poort 80 en 443 open staan.

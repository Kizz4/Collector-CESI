// Pic sur le catalogue : des visiteurs lisent la liste, une fiche et ses photos pendant que des
// vendeurs déposent. Lancé par run.sh, qui donne PUBLIC_URL, DEMO_PASSWORD, MODE, RUN_ID,
// PEAK_VISITS_PER_SECOND et DEPOSITS_PER_SECOND.
//
// k6 finit au rouge (code 99) quand un seuil n'est pas tenu.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { sha256, randomBytes } from 'k6/crypto';
import { b64decode, b64encode } from 'k6/encoding';
import { Counter } from 'k6/metrics';

const { PUBLIC_URL, DEMO_PASSWORD, RUN_ID } = __ENV;
const isShort = __ENV.MODE === 'short';
const peak = Number(__ENV.PEAK_VISITS_PER_SECOND);
const depositRate = Number(__ENV.DEPOSITS_PER_SECOND);

const API = `${PUBLIC_URL}/api`;
const OIDC = `${PUBLIC_URL}/auth/realms/collector/protocol/openid-connect`;
const REDIRECT_URI = `${PUBLIC_URL}/connexion/retour`;
const CLIENT_ID = 'collector-web';
// Pas camille : son espace reste lisible quand la charge tourne pendant une démonstration.
const SELLER = 'lou';
const TOKEN_MARGIN_SECONDS = 60;
// Un navigateur ne charge d'abord que les vignettes visibles (loading="lazy").
const COVERS_SEEN = 6;

const stages = isShort
  ? [{ target: 3, duration: '30s' }, { target: 3, duration: '30s' }]
  : [
      { target: peak, duration: '30s' },
      { target: peak, duration: '4m' },
      { target: 1, duration: '30s' },
    ];
const totalDuration = isShort ? '60s' : '5m';

const acceptedDeposits = new Counter('accepted_deposits');

// NF1 : 95 % des réponses sous 500 ms, moins de 1 % d'erreurs. En essai court (2 CPU en CD), le
// temps est mesuré mais ne bloque pas.
const latency = isShort ? ['max>=0'] : ['p(95)<500'];

export const options = {
  // Une connexion neuve à chaque visite : des connexions gardées resteraient sur les anciennes copies.
  noVUConnectionReuse: true,
  discardResponseBodies: true,
  scenarios: {
    visitors: {
      exec: 'visit',
      executor: 'ramping-arrival-rate',
      startRate: 1,
      timeUnit: '1s',
      preAllocatedVUs: 300,
      maxVUs: 800,
      stages,
    },
    sellers: {
      exec: 'deposit',
      executor: 'constant-arrival-rate',
      rate: depositRate * 10,
      timeUnit: '10s',
      duration: totalDuration,
      preAllocatedVUs: 2,
      maxVUs: 6,
    },
  },
  thresholds: {
    'http_req_failed{kind:visitor}': ['rate<0.01'],
    'http_req_duration{kind:visitor}': latency,
    'http_req_failed{kind:seller}': ['rate<0.01'],
    'http_req_duration{kind:seller}': ['max>=0'],
    checks: ['rate>0.99'],
  },
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
};

const visitor = (name, extra = {}) => ({ tags: { kind: 'visitor', name }, ...extra });

// Les photos des vendeurs sont celles d'un article déjà en vitrine : aucun fichier à fournir.
export function setup() {
  const page = http.get(`${API}/articles?size=1`, { responseType: 'text' });
  if (page.status !== 200 || page.json('items').length === 0) {
    throw new Error('Catalogue vide ou injoignable : lancer tests/acceptance/seed-catalog.sh');
  }
  const photo = http.get(`${PUBLIC_URL}${page.json('items.0.coverPhotoUrl')}`, { responseType: 'binary' });
  if (photo.status !== 200) throw new Error(`Photo d'exemple : statut ${photo.status}`);
  return { photo: b64encode(photo.body) };
}

export function visit() {
  const categories = http.get(`${API}/categories`, visitor('categories', { responseType: 'text' }));
  // Une visite sur trois filtre par catégorie.
  const filter =
    categories.status === 200 && Math.random() < 0.33
      ? `&category=${pick(categories.json()).code}`
      : '';
  const list = http.get(`${API}/articles?page=0&size=12${filter}`, visitor('liste', { responseType: 'text' }));
  if (!check(list, { 'liste servie': (r) => r.status === 200 })) return;
  const items = list.json('items');
  if (items.length === 0) return;
  http.batch(items.slice(0, COVERS_SEEN).map((item) => ['GET', `${PUBLIC_URL}${item.coverPhotoUrl}`, null, visitor('photo')]));
  sleep(1 + Math.random() * 2);

  const detail = http.get(`${API}/articles/${pick(items).id}`, visitor('fiche', { responseType: 'text' }));
  if (!check(detail, { 'fiche servie': (r) => r.status === 200 })) return;
  const photos = http.batch(detail.json('photoUrls').map((url) => ['GET', `${PUBLIC_URL}${url}`, null, visitor('photo')]));
  check(photos, { 'photos servies': (all) => all.every((r) => r.status === 200) });
  sleep(1 + Math.random() * 2);
}

// k6 donne à chaque vendeur sa propre copie de ces variables.
let tokens = null;
let renewAt = 0;
let photoBytes = null;

export function deposit(data) {
  const token = currentToken();
  if (token === null) return;
  photoBytes = photoBytes || b64decode(data.photo);

  // Des lettres et de petits nombres seulement : rien qui ressemble à un téléphone.
  const article = {
    title: `Charge ${RUN_ID} ${__VU}-${__ITER}`,
    description: 'Depot fait pendant un essai de charge, objet de collection en bon etat general.',
    categoryCode: 'POSTER',
    price: 20,
    shippingCost: 3,
  };
  const boundary = `----k6${RUN_ID}`;
  const answer = http.post(`${API}/articles`, multipart(boundary, article, [photoBytes, photoBytes]), {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': `multipart/form-data; boundary=${boundary}` },
    tags: { kind: 'seller', name: 'depot' },
  });
  if (check(answer, { 'dépôt accepté': (r) => r.status === 201 })) acceptedDeposits.add(1);
}

// Le corps est écrit ici : k6 ne sait pas envoyer deux fichiers sous le même nom.
function multipart(boundary, article, photos) {
  const ascii = (text) => Uint8Array.from(text, (character) => character.charCodeAt(0));
  const part = (disposition, type) =>
    ascii(`--${boundary}\r\nContent-Disposition: form-data; ${disposition}\r\nContent-Type: ${type}\r\n\r\n`);
  const chunks = [
    part('name="article"; filename="article.json"', 'application/json'),
    ascii(`${JSON.stringify(article)}\r\n`),
  ];
  photos.forEach((photo, index) => {
    chunks.push(part(`name="photos"; filename="photo-${index}.jpg"`, 'image/jpeg'), new Uint8Array(photo), ascii('\r\n'));
  });
  chunks.push(ascii(`--${boundary}--\r\n`));
  const body = new Uint8Array(chunks.reduce((size, chunk) => size + chunk.length, 0));
  let offset = 0;
  for (const chunk of chunks) {
    body.set(chunk, offset);
    offset += chunk.length;
  }
  return body.buffer;
}

function currentToken() {
  if (tokens && Date.now() < renewAt) return tokens.access_token;
  const form = tokens
    ? { grant_type: 'refresh_token', refresh_token: tokens.refresh_token }
    : authorizationCode(SELLER);
  if (form === null) return null;
  const answer = http.post(`${OIDC}/token`, { client_id: CLIENT_ID, ...form }, {
    responseType: 'text',
    tags: { kind: 'login', name: 'jeton' },
  });
  if (!check(answer, { 'jeton obtenu': (r) => r.status === 200 })) {
    tokens = null;
    return null;
  }
  tokens = answer.json();
  renewAt = Date.now() + (tokens.expires_in - TOKEN_MARGIN_SECONDS) * 1000;
  return tokens.access_token;
}

// Le parcours du site : page de connexion, mot de passe, puis le code échangé avec PKCE.
function authorizationCode(username) {
  const verifier = b64encode(randomBytes(48), 'rawurl');
  const query = {
    client_id: CLIENT_ID,
    response_type: 'code',
    scope: 'openid profile',
    redirect_uri: REDIRECT_URI,
    code_challenge: sha256(verifier, 'base64rawurl'),
    code_challenge_method: 'S256',
  };
  const search = Object.entries(query).map(([name, value]) => `${name}=${encodeURIComponent(value)}`).join('&');
  const jar = new http.CookieJar();
  const page = http.get(`${OIDC}/auth?${search}`, { jar, responseType: 'text', tags: { kind: 'login', name: 'connexion' } });
  const action = page.status === 200 ? page.html().find('form').attr('action') : undefined;
  const answer = action
    ? http.post(action, { username, password: DEMO_PASSWORD }, { jar, redirects: 0, tags: { kind: 'login', name: 'connexion' } })
    : null;
  const location = answer && answer.headers.Location;
  const code = location && /[?&]code=([^&]+)/.exec(location);
  if (!check(code, { 'connexion réussie': (found) => Boolean(found) })) return null;
  return {
    grant_type: 'authorization_code',
    code: decodeURIComponent(code[1]),
    redirect_uri: REDIRECT_URI,
    code_verifier: verifier,
  };
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

// Les mesures seules, sur la sortie standard que run.sh range : `data` porte aussi ce que rend setup().
export function handleSummary(data) {
  const metrics = Object.fromEntries(Object.entries(data.metrics).map(([name, metric]) => [name, metric.values]));
  const thresholds = Object.entries(data.metrics).flatMap(([name, metric]) =>
    Object.entries(metric.thresholds || {}).map(([condition, result]) => ({ metric: name, condition, ok: result.ok })),
  );
  return { stdout: JSON.stringify({ metrics, thresholds }, null, 2) };
}

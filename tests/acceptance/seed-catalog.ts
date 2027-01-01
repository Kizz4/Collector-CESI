// Jeu d'articles de démonstration : 40 en ligne, 2 « à vérifier » et 2 « refusés », tous déposés par
// l'API avec le compte camille. Rejouable : un titre déjà déposé n'est pas redéposé.
// Lancé par seed-catalog.sh.
import { chromium, type Page } from '@playwright/test'
import { call, submit, waitForVerdict, type Photo, type SellerArticle, type Status } from './lib/api.ts'
import { DESIGNS, photo, VIEWS } from './lib/drawings.ts'
import { ACCOUNTS } from './lib/env.ts'
import { openSession } from './lib/keycloak.ts'

type Item = [design: number, price: number, shippingCost: number, title: string, description: string]

const ONLINE: Record<string, Item[]> = {
  FIGURINE: [
    [0, 80, 6.5, 'Cosmonaute articulé, série lunaire', 'Casque et sac dorsal d’origine. Les articulations tiennent la pose, quelques rayures sur les bottes.'],
    [1, 42, 5, 'Robot à remontoir en tôle', 'Le mécanisme fonctionne encore et fait avancer le robot sur une cinquantaine de centimètres.'],
    [2, 15, 3, 'Petit dinosaure articulé', 'Jouet souple des années quatre-vingt-dix, mâchoire mobile, aucune pièce cassée ni recollée.'],
    [3, 55, 5, 'Chevalier à l’écu, figurine peinte', 'Peinture d’époque bien conservée, l’épée et le bouclier se retirent. Vendu avec son socle.'],
    [0, 130, 8, 'Explorateur de l’espace et sa capsule', 'Ensemble complet avec la notice illustrée. La capsule s’ouvre et accueille le personnage.'],
    [1, 68, 6, 'Robot marcheur à antenne', 'Fonctionne avec sa clé d’origine. La tôle présente une patine régulière sans trace de rouille.'],
    [2, 22, 4, 'Dinosaure à crête, modèle souple', 'Conservé dans un carton à l’abri de la lumière, les couleurs sont restées très vives.'],
    [3, 36, 4.5, 'Garde du donjon, petit format', 'Figurine de sept centimètres environ, idéale pour compléter une vitrine de château fort.'],
    [1, 210, 12, 'Grand robot d’étagère, édition ancienne', 'Pièce imposante d’une trentaine de centimètres, boîte présente avec des coins usés.'],
    [0, 95, 7, 'Astronaute à visière noire', 'Visière intacte et décalcomanies complètes. Jamais exposé au soleil, acheté pour une collection.'],
  ],
  SNEAKERS: [
    [0, 145, 9.9, 'Baskets montantes, pointure 42', 'Portées deux fois, semelles propres et lacets de rechange fournis avec la boîte.'],
    [1, 220, 0, 'Baskets de course en daim, neuves', 'Jamais portées, encore garnies de leur papier. Pointure 41, coloris d’une série limitée.'],
    [2, 95, 9.9, 'Tennis basses à bande latérale', 'Cuir souple nettoyé avec soin, légères marques de pliure sur le dessus. Pointure 39.'],
    [3, 120, 10, 'Bottines de marche patinées', 'Cuir graissé régulièrement, semelles crantées en bon état. Pointure 43, cousu main.'],
    [0, 175, 0, 'Montantes vintage à œillets, 44', 'Modèle des années quatre-vingt, colle reprise proprement par un cordonnier il y a peu.'],
    [1, 88, 8, 'Chaussures de running rétro', 'Style des premières courses sur route, mousse encore ferme. Pointure 40, sans boîte.'],
    [2, 60, 6, 'Baskets de salle à semelle gomme', 'Semelle gomme peu marquée, doublure intacte. Une belle paire à porter tous les jours.'],
    [0, 320, 0, 'Paire montante numérotée, neuve', 'Série numérotée achetée à sa sortie et rangée depuis. Étiquettes et sac en toile fournis.'],
    [3, 75, 9, 'Boots d’atelier à bout renforcé', 'Solides et confortables après rodage, quelques éclats de peinture qui partent au brossage.'],
    [1, 410, 0, 'Prototype de course jamais commercialisé', 'Paire de présentation conservée par un ancien vendeur, facture et boîte neutre fournies.'],
  ],
  POSTER: [
    [0, 35, 0, 'Affiche de cinéma de quartier, 1978', 'Affiche pliée comme à l’époque, couleurs franches, deux petits trous de punaise dans les angles.'],
    [1, 60, 7, 'Affiche de tournée au disque noir', 'Sérigraphie en trois tons sur papier épais, roulée et conservée dans un tube en carton.'],
    [2, 28, 5, 'Carte murale scolaire des volcans', 'Carte entoilée venant d’une salle de classe, baguettes en bois d’origine en haut et en bas.'],
    [3, 44, 6, 'Affiche de fête foraine, grande roue', 'Tirage ancien aux couleurs chaudes, petite déchirure réparée au dos avec du papier neutre.'],
    [0, 90, 8, 'Affiche de festival du film, grand format', 'Format cent vingt par cent soixante, jamais affichée, stockée à plat entre deux cartons.'],
    [1, 52, 6, 'Poster de concert en plein air', 'Impression d’époque achetée à l’entrée, bords nets, aucune trace d’humidité ni de ruban.'],
    [2, 39, 5, 'Planche pédagogique du relief', 'Planche illustrée aux légendes lisibles, papier légèrement jauni qui fait tout son charme.'],
    [3, 110, 9, 'Affiche de manège ancien, entoilée', 'Entoilage réalisé par un atelier, prête à encadrer. Les plis d’origine restent discrets.'],
    [0, 25, 4, 'Petite affiche de séance du dimanche', 'Format réduit pour un couloir ou un bureau, très bon état général, envoyée à plat.'],
    [1, 75, 7, 'Sérigraphie musicale signée au crayon', 'Exemplaire numéroté et signé en marge, acheté directement à l’imprimeur après le concert.'],
  ],
  VIDEOTAPE: [
    [0, 18, 4, 'Cassette d’un film d’aventures', 'Boîtier d’origine avec sa jaquette, bande relue en entier sans saute ni neige à l’image.'],
    [1, 9.5, 3.5, 'Dessins animés du mercredi, volume 2', 'Quatre épisodes enregistrés en studio, jaquette un peu pâlie mais complète et lisible.'],
    [2, 32, 4, 'Concert filmé, cassette collector', 'Édition avec livret de huit pages, le son et l’image sont restés d’une bonne tenue.'],
    [3, 25, 4, 'Coffret documentaire sur les océans', 'Trois cassettes dans leur fourreau cartonné, visionnées une seule fois chacune.'],
    [0, 45, 5, 'Film d’aventures sous film plastique', 'Exemplaire jamais ouvert, trouvé dans le stock d’un ancien vidéoclub du quartier.'],
    [1, 12, 3.5, 'Contes animés pour le soir', 'Une cassette douce et rigolote, boîtier rigide sans fissure, étiquette bien collée.'],
    [2, 120, 6, 'Concert rare, tirage de club', 'Tirage réservé aux adhérents d’un club d’amateurs, numéro écrit à la main sur la tranche.'],
    [3, 14, 4, 'Documentaire sur les trains à vapeur', 'Images tournées le long de plusieurs lignes, commentaire posé, bande en parfait état.'],
    [0, 22, 4, 'Grande aventure en deux cassettes', 'Les deux parties réunies dans un boîtier double, petite étiquette de vidéoclub au dos.'],
    [1, 16, 3.5, 'Compilation de séries animées', 'Une heure et demie de génériques et d’épisodes, idéale pour une soirée souvenirs.'],
  ],
}

interface Expected {
  category: string
  item: Item
  status: Status
}

const HELD: Expected[] = [
  {
    category: 'VIDEOTAPE',
    status: 'NEEDS_REVIEW',
    item: [2, 390, 4, 'Cassette d’un concert, édition limitée', 'Édition très recherchée, conservée dans son étui avec le billet du soir de l’enregistrement.'],
  },
  {
    category: 'POSTER',
    status: 'NEEDS_REVIEW',
    item: [3, 450, 0, 'Grande affiche entoilée de fête foraine', 'Pièce de très grand format, restaurée par un atelier, envoyée en caisse de protection.'],
  },
  {
    category: 'FIGURINE',
    status: 'REJECTED',
    item: [3, 55, 5, 'Lot de chevaliers peints à la main', 'Appelez-moi au 06 12 34 56 78 pour voir le lot avant l’achat.'],
  },
  {
    category: 'SNEAKERS',
    status: 'REJECTED',
    item: [1, 75, 6, 'Baskets de salle basses', 'Très bon état.'],
  },
]

/** Chaque dessin SVG devient un PNG par le navigateur : l'API n'accepte que JPEG et PNG. */
async function render(page: Page, svg: string, name: string): Promise<Photo> {
  await page.setContent(`<style>body{margin:0}svg{display:block}</style>${svg}`)
  return { name, mimeType: 'image/png', buffer: await page.screenshot() }
}

const entries: Expected[] = [
  ...Object.entries(ONLINE).flatMap(([category, items]) =>
    items.map((item): Expected => ({ category, item, status: 'ONLINE' })),
  ),
  ...HELD,
]
// Les catégories alternent dans la vitrine, la plus récente en tête.
const ordered = entries.map((entry, index) => ({ entry, rank: (index % 10) * 10 + Math.floor(index / 10) }))
ordered.sort((a, b) => a.rank - b.rank)

const seller = await openSession(ACCOUNTS.seller)
const existing = await call<SellerArticle[]>('/me/articles', { token: await seller.token() })
if (existing.status !== 200) throw new Error(`Liste des articles de camille : statut ${existing.status}`)
const known = new Set(existing.body.map((article) => article.title))

const browser = await chromium.launch()
const page = await browser.newPage({ viewport: { width: 800, height: 800 } })
const submitted: { id: string; title: string; status: Status }[] = []
try {
  for (const [position, { entry }] of ordered.entries()) {
    const { category, item, status } = entry
    const [design, price, shippingCost, title, description] = item
    if (known.has(title)) continue
    if (!DESIGNS[category][design]) throw new Error(`Dessin absent pour ${title}`)
    // Deux ou trois vues, à tour de rôle.
    const photos: Photo[] = []
    for (let view = 0; view < VIEWS - (position % 2); view++) {
      photos.push(await render(page, photo(category, design, position, view), `vue-${view + 1}.png`))
    }
    const article = await submit(
      await seller.token(),
      { title, description, categoryCode: category, price, shippingCost },
      photos,
    )
    submitted.push({ id: article.id, title, status })
  }
} finally {
  await browser.close()
}

let unexpected = 0
for (const { id, title, status } of submitted) {
  const article = await waitForVerdict(seller, id)
  if (article.status !== status) {
    unexpected++
    console.error(`« ${title} » : ${article.status} au lieu de ${status} (${article.reasons.join(', ')})`)
  }
}
console.log(`${submitted.length} articles déposés, ${entries.length - submitted.length} déjà présents.`)
if (unexpected > 0) process.exitCode = 1

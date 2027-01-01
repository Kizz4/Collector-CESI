// Les photos des articles de démonstration : des formes simples dans la palette du site, dessinées
// ici. Aucune marque, aucun personnage ni image protégée.

const PAPER = '#f7f1e3'
const SHEET = '#fffcf4'
const INK = '#211c16'
const RULE = '#b9aa91'

const GROUNDS = ['#e9dfc9', '#d9e0d2', '#efd9c3', '#d5dde0', '#e6d3cd']
/** Couleur principale et couleur d'appoint de chaque déclinaison. */
const COLORS: [string, string][] = [
  ['#a8321a', '#d9a441'],
  ['#2f5d62', '#a8321a'],
  ['#6b4c1e', '#2f5d62'],
  ['#3f4f75', '#d9a441'],
  ['#55493c', '#c0603f'],
]

type Design = (main: string, second: string) => string

const line = (width = 5, color = INK) => `stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round"`

const FIGURINES: Design[] = [
  // Astronaute
  (m, s) => `<g ${line()}><rect x="150" y="165" width="100" height="105" rx="28" fill="${SHEET}"/>
    <rect x="118" y="175" width="34" height="80" rx="16" fill="${m}"/><rect x="248" y="175" width="34" height="80" rx="16" fill="${m}"/>
    <rect x="158" y="265" width="36" height="75" rx="14" fill="${SHEET}"/><rect x="206" y="265" width="36" height="75" rx="14" fill="${SHEET}"/>
    <circle cx="200" cy="115" r="58" fill="${SHEET}"/><ellipse cx="200" cy="118" rx="40" ry="32" fill="${INK}"/>
    <path d="M178 106q14-14 34-9" fill="none" stroke="${SHEET}"/><rect x="172" y="190" width="56" height="34" rx="6" fill="${s}"/>
    <path d="M156 328h32M212 328h32" fill="none" stroke="${m}" stroke-width="16"/></g>`,
  // Robot à remontoir
  (m, s) => `<g ${line()}><path d="M200 55v30" fill="none"/><circle cx="200" cy="50" r="12" fill="${s}"/>
    <rect x="145" y="85" width="110" height="80" rx="10" fill="${m}"/><circle cx="175" cy="120" r="16" fill="${SHEET}"/><circle cx="225" cy="120" r="16" fill="${SHEET}"/>
    <path d="M170 146h60M185 140v12M200 140v12M215 140v12" fill="none"/>
    <rect x="130" y="175" width="140" height="110" rx="8" fill="${m}"/><rect x="158" y="195" width="84" height="55" fill="${SHEET}"/>
    <circle cx="178" cy="222" r="11" fill="${s}"/><path d="M200 235l30-26" fill="none"/>
    <path d="M130 195l-42 30v40M270 195l42 30v40" fill="none" stroke-width="16"/>
    <rect x="150" y="285" width="36" height="55" fill="${s}"/><rect x="214" y="285" width="36" height="55" fill="${s}"/>
    <path d="M270 240h40m0-22v44" fill="none" stroke-width="9"/></g>`,
  // Dinosaure articulé
  (m, s) => `<g ${line()}><path d="M70 300q10-70 90-85l40-100q8-35 55-32 60 8 62 42l-70 12q5 70-40 108l-5 95h-35v-60l-35 10-8 50h-34l5-65q-10 40-25 25z" fill="${m}"/>
    <circle cx="258" cy="112" r="8" fill="${SHEET}"/><path d="M262 140h48m-40-5l6 10 7-10 7 10 7-10" fill="none"/>
    <path d="M118 238l8-30 16 22 12-32 14 26 20-30 5 30" fill="${s}"/><path d="M220 225l35 22-8 12" fill="none" stroke-width="11"/>
    <circle cx="170" cy="255" r="7" fill="${s}"/><circle cx="110" cy="285" r="6" fill="${s}"/></g>`,
  // Chevalier
  (m, s) => `<g ${line()}><path d="M200 52q38-10 42 24l-42 6z" fill="${s}"/><path d="M162 80h76v62q-38 22-76 0z" fill="${RULE}"/><path d="M170 108h60M200 100v42" fill="none"/>
    <path d="M152 158h96l16 112H136z" fill="${m}"/><path d="M200 162v104M158 215h84" fill="none" stroke="${SHEET}"/>
    <path d="M158 270h34v72h-40zM208 270h34l6 72h-40z" fill="${RULE}"/>
    <path d="M285 80v200m-22-42h44" fill="none" stroke-width="12"/>
    <path d="M82 168h72v48q-4 42-36 58-32-16-36-58z" fill="${s}"/><circle cx="118" cy="210" r="17" fill="${SHEET}"/></g>`,
]

const SNEAKERS: Design[] = [
  // Montante
  (m, s) => `<g ${line()}><path d="M80 280V140q40-14 75 8l30 55q40 30 120 45 38 10 38 52z" fill="${m}"/>
    <path d="M70 280h278v32q0 14-18 14H88q-18 0-18-18z" fill="${SHEET}"/><path d="M80 303h260" fill="none" stroke="${RULE}"/>
    <path d="M155 150l-22 30M172 178l-30 24M192 205l-28 24M222 222l-22 26" fill="none" stroke="${SHEET}" stroke-width="9"/>
    <path d="M82 170q60 20 70 108" fill="none" stroke="${s}" stroke-width="16"/><circle cx="118" cy="215" r="19" fill="${SHEET}"/></g>`,
  // Course
  (m, s) => `<g ${line()}><path d="M60 270q-2-70 40-85 35 35 80 10l30-20q30 45 100 65 40 10 38 40z" fill="${m}"/>
    <path d="M55 270h295q10 40-40 42l-60 2q-30 20-70 8H80q-30 0-25-52z" fill="${SHEET}"/>
    <path d="M70 292l30-8 30 12 30-12 30 12 30-12" fill="none" stroke="${RULE}"/>
    <path d="M105 245q70 14 110-36-20 45-108 62z" fill="${s}"/><path d="M215 195l-24 22M238 210l-22 24M262 220l-18 22" fill="none" stroke="${SHEET}" stroke-width="8"/></g>`,
  // Tennis basse
  (m, s) => `<g ${line()}><path d="M68 285v-82q30-6 45 12 35 24 75-6 40 35 112 52 45 10 40 30z" fill="${SHEET}"/>
    <path d="M60 280h285v22q0 14-20 14H78q-18 0-18-16z" fill="${RULE}"/><path d="M95 282q10-40 70-46l20 46z" fill="${m}"/>
    <path d="M180 220l110 45" fill="none" stroke="${m}" stroke-width="20"/><path d="M68 210l25 6v60H68z" fill="${s}"/>
    <path d="M190 225l-14 18M215 238l-14 18M240 248l-12 18" fill="none" stroke-width="7"/></g>`,
  // Bottine de marche
  (m, s) => `<g ${line()}><path d="M95 285V110h85v95q25 30 100 40 55 8 55 40z" fill="${m}"/>
    <path d="M82 282h262v36h-30v-14h-22v14h-30v-14h-22v14h-30v-14h-22v14H82z" fill="${INK}"/>
    <path d="M95 135h85" fill="none" stroke="${s}" stroke-width="22"/><path d="M180 165l-40 25M180 195l-42 22M188 222l-36 22" fill="none" stroke="${SHEET}" stroke-width="8"/>
    <path d="M100 255q60 0 75 28M262 245q-8 24 6 40" fill="none" stroke="${SHEET}" stroke-width="5"/></g>`,
]

const poster = (ground: string, inner: string) => `<g ${line()}><rect x="92" y="38" width="216" height="324" fill="${SHEET}"/>
  <rect x="108" y="54" width="184" height="236" fill="${ground}"/>${inner}
  <path d="M118 315h164M140 340h120" fill="none" stroke-width="11"/></g>`

const POSTERS: Design[] = [
  // Cinéma de quartier
  (m, s) => poster(m, `<path d="M170 250l-40-180h140l-40 180z" fill="${s}" stroke="none"/><circle cx="200" cy="130" r="38" fill="${SHEET}"/>
    <path d="M165 288v-60q35-30 70 0v60z" fill="${INK}"/><circle cx="200" cy="205" r="18" fill="${INK}"/><path d="M108 265l45-30M292 265l-45-30" fill="none" stroke="${SHEET}"/>`),
  // Tournée
  (m, s) => poster(s, `<circle cx="200" cy="170" r="78" fill="${INK}"/><circle cx="200" cy="170" r="52" fill="none" stroke="${RULE}" stroke-width="3"/>
    <circle cx="200" cy="170" r="28" fill="${m}"/><circle cx="200" cy="170" r="5" fill="${SHEET}"/>
    <path d="M118 74h80M118 94h50M200 265h82" fill="none" stroke="${SHEET}" stroke-width="10"/>`),
  // Carte des volcans
  (m, s) => poster(PAPER, `<path d="M108 290l70-150q14-18 30 0l84 150z" fill="${m}"/><path d="M164 170q14-26 30-30 22 4 32 34l-18-8-14 20-12-18z" fill="${s}"/>
    <path d="M193 132q-26-26-4-46 2-28 30-22 30-6 28 22 10 22-18 26" fill="${RULE}"/><path d="M108 235q40 12 55-10M230 245q30-8 62 14" fill="none" stroke-width="3"/>
    <path d="M120 70h50M120 88h34" fill="none" stroke-width="6"/>`),
  // Fête foraine
  (m, s) => poster(m, `<circle cx="200" cy="155" r="80" fill="none" stroke="${SHEET}" stroke-width="7"/>
    <path d="M200 75v160M120 155h160M143 98l114 114M257 98L143 212" fill="none" stroke="${SHEET}" stroke-width="4"/>
    <g fill="${s}"><circle cx="200" cy="75" r="13"/><circle cx="257" cy="98" r="13"/><circle cx="280" cy="155" r="13"/><circle cx="257" cy="212" r="13"/><circle cx="143" cy="212" r="13"/><circle cx="120" cy="155" r="13"/><circle cx="143" cy="98" r="13"/></g>
    <path d="M200 155l-55 135h110z" fill="${INK}"/><circle cx="200" cy="155" r="16" fill="${SHEET}"/>`),
]

const tape = (label: string) => `<g ${line()}><rect x="48" y="105" width="304" height="192" rx="12" fill="${INK}"/>
  <rect x="72" y="125" width="256" height="92" rx="6" fill="${SHEET}"/>${label}
  <rect x="108" y="230" width="184" height="44" rx="22" fill="${RULE}"/><circle cx="135" cy="252" r="15" fill="${SHEET}"/><circle cx="265" cy="252" r="15" fill="${SHEET}"/>
  <path d="M135 241v22M124 252h22M265 241v22M254 252h22" fill="none" stroke-width="3"/><path d="M110 297v-14h180v14" fill="none" stroke="${RULE}"/></g>`

const TAPES: Design[] = [
  // Aventures
  (m, s) => tape(`<path d="M80 210l55-65 30 35 38-50 55 60 20-18 40 38z" fill="${m}"/><circle cx="295" cy="150" r="15" fill="${s}"/>`),
  // Dessins animés
  (m, s) => tape(`<circle cx="130" cy="170" r="30" fill="${s}"/><path d="M185 200l30-60 30 60z" fill="${m}"/><rect x="265" y="145" width="45" height="50" fill="${s}"/><path d="M118 176q12 12 24 0M120 160v4M140 160v4" fill="none"/>`),
  // Concert
  (m, s) => tape(`<rect x="72" y="125" width="256" height="92" rx="6" fill="${m}"/><path d="M95 190v-38M120 200v-58M145 185v-28M170 205v-68M195 192v-42M220 200v-58M245 180v-18M270 196v-50M295 188v-34" fill="none" stroke="${s}" stroke-width="13"/>`),
  // Documentaire
  (m, s) => tape(`<circle cx="140" cy="171" r="34" fill="${m}"/><path d="M108 162q30 14 62-4M130 138q-14 30 6 66" fill="none" stroke="${SHEET}" stroke-width="4"/><path d="M195 150h110M195 172h90M195 194h105" fill="none" stroke="${s}" stroke-width="9"/>`),
]

export const DESIGNS: Record<string, Design[]> = {
  FIGURINE: FIGURINES,
  SNEAKERS,
  POSTER: POSTERS,
  VIDEOTAPE: TAPES,
}

/** Vue d'ensemble, détail de près, puis l'objet dans sa boîte. */
export const VIEWS = 3

/** Une photo carrée en SVG. `item` choisit les couleurs, `view` le cadrage. */
export function photo(categoryCode: string, design: number, item: number, view: number): string {
  const [main, second] = COLORS[item % COLORS.length]
  const ground = GROUNDS[(item + view) % GROUNDS.length]
  const object = DESIGNS[categoryCode][design](main, second)
  const shadow = `<ellipse cx="200" cy="350" rx="130" ry="14" fill="${INK}" opacity="0.14"/>`
  const table = `<path d="M0 320h400v80H0z" fill="${INK}" opacity="0.06"/>`
  const views = [
    `${table}${shadow}${object}`,
    // Détail : le même objet, vu de près et de biais.
    `<g transform="translate(200 200) rotate(${item % 2 === 0 ? -7 : 7}) scale(1.9) translate(-200 -185)">${object}</g>`,
    // En boîte : couvercle ouvert, étiquette.
    `<rect x="30" y="30" width="340" height="340" rx="6" fill="${second}" opacity="0.9"/><rect x="48" y="48" width="304" height="304" fill="${PAPER}"/>
     <g transform="translate(200 188) scale(0.76) translate(-200 -200)">${object}</g>
     <rect x="240" y="300" width="96" height="36" fill="${SHEET}" stroke="${INK}" stroke-width="3"/><path d="M252 312h70M252 324h45" stroke="${main}" stroke-width="5"/>`,
  ]
  // Grain du papier, le même à chaque génération.
  const grain = Array.from({ length: 90 }, (_, i) => {
    const x = (i * 149 + item * 37) % 400
    const y = (i * 233 + view * 71) % 400
    return `<circle cx="${x}" cy="${y}" r="1.4"/>`
  }).join('')
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 400" width="800" height="800">
    <rect width="400" height="400" fill="${ground}"/><g fill="${INK}" opacity="0.12">${grain}</g>${views[view]}</svg>`
}

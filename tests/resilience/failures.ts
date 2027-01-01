// Les six scènes de panne. Lancé par run.sh, qui prépare l'environnement et remet le cluster en
// état quoi qu'il arrive.
import { mkdirSync, writeFileSync } from 'node:fs'
import { call, draft, myArticle, submit } from '../acceptance/lib/api.ts'
import { kubectl, podNames, readJson, scale, startModeration, stopModeration, waitNoPod, waitRollout } from '../acceptance/lib/cluster.ts'
import { ACCOUNTS, env, pause } from '../acceptance/lib/env.ts'
import { openSession } from '../acceptance/lib/keycloak.ts'

const DEPOSITS = 8
/** Lectures envoyées par seconde pendant les scènes `pod`, `rollout` et `database`. */
const READS_PER_SECOND = Number(process.env.READS_PER_SECOND || 20)
const REQUEST_TIMEOUT_MS = 5000
const VERDICT_TIMEOUT_MS = 240_000
const WARM_UP_MS = 5000
const COOL_DOWN_MS = 10_000
/** Base en une seule copie : une coupure est admise, mais plus courte que ceci et sans intervention. */
const MAX_OUTAGE_MS = 60_000
/** Durée de l'arrêt de la base dans la scène `database-stopped`. */
const DATABASE_STOP_MS = 60_000
/** Au-delà, la scène n'attend plus le retour. */
const RECOVERY_DEADLINE_MS = 180_000

interface Report {
  broken: string
  expected: string
  measured: [string, string | number][]
  passed: boolean
}

const seconds = (from: number, to = Date.now()) => Number(((to - from) / 1000).toFixed(1))

const seller = await openSession(ACCOUNTS.seller)

/** Dépose pendant la panne : les identifiants acceptés, et le nombre de refus. */
async function deposit(label: string) {
  const accepted: string[] = []
  let refused = 0
  for (let i = 0; i < DEPOSITS; i++) {
    try {
      accepted.push((await submit(await seller.token(), draft(label))).id)
    } catch (error) {
      refused++
      console.error((error as Error).message)
    }
  }
  return { accepted, refused }
}

async function countPending(ids: string[]): Promise<number> {
  let pending = 0
  for (const id of ids) {
    if ((await myArticle(await seller.token(), id)).status === 'PENDING_SCREENING') pending++
  }
  return pending
}

/** Attend que chaque dépôt ait son verdict ; rend ceux qui n'en ont toujours pas. */
async function waitForAllVerdicts(ids: string[]): Promise<number> {
  const deadline = Date.now() + VERDICT_TIMEOUT_MS
  let pending = await countPending(ids)
  while (pending > 0 && Date.now() < deadline) {
    await pause(2000)
    pending = await countPending(ids)
  }
  return pending
}

/** Un service dont dépend le verdict est arrêté, des articles sont déposés, puis il revient. */
async function depositWhileDown(label: string, stop: () => Promise<unknown>, start: () => Promise<unknown>) {
  const stoppedAt = Date.now()
  await stop()
  let deposits: Awaited<ReturnType<typeof deposit>>
  let pendingWhileDown: number
  try {
    deposits = await deposit(label)
    await pause(5000)
    pendingWhileDown = await countPending(deposits.accepted)
  } catch (error) {
    await start()
    throw error
  }
  const restartedAt = Date.now()
  await start()
  const lost = await waitForAllVerdicts(deposits.accepted)
  const measured: Report['measured'] = [
    ['Dépôts tentés', DEPOSITS],
    ['Dépôts refusés', deposits.refused],
    ['Restés « en contrôle » pendant la panne', pendingWhileDown],
    ['Dépôts perdus (sans verdict)', lost],
    ['Durée de la panne (s)', seconds(stoppedAt, restartedAt)],
    ['Reprise : de la remise en route au dernier verdict (s)', seconds(restartedAt)],
  ]
  const passed = deposits.refused === 0 && lost === 0 && pendingWhileDown === deposits.accepted.length
  return { measured, passed }
}

/**
 * Lit le catalogue à débit constant et note chaque échec, pendant que `disrupt` casse.
 * `prepare` passe juste avant, déjà sous les lectures, hors du temps de reprise mesuré.
 */
async function readWhile(disrupt: () => Promise<unknown>, prepare: () => Promise<unknown> = async () => {}) {
  const first = await call<{ items: { id: string }[] }>('/articles')
  const articleId = first.body.items[0]?.id
  if (!articleId) throw new Error('Catalogue vide : lancer tests/acceptance/seed-catalog.sh')
  const paths = ['/articles', `/articles/${articleId}`, '/categories']
  const inFlight: Promise<void>[] = []
  const failures: { at: number; cause: string }[] = []
  let sent = 0

  const timer = setInterval(() => {
    const at = Date.now()
    inFlight.push(
      call(paths[sent++ % paths.length], { timeoutMs: REQUEST_TIMEOUT_MS }).then(
        ({ status }) => void (status === 200 || failures.push({ at, cause: `statut ${status}` })),
        (error: Error) => void failures.push({ at, cause: error.name }),
      ),
    )
  }, 1000 / READS_PER_SECOND)

  let disruptedAt = 0
  let recoveredAt = 0
  try {
    await pause(WARM_UP_MS)
    await prepare()
    disruptedAt = Date.now()
    await disrupt()
    recoveredAt = Date.now()
    await pause(COOL_DOWN_MS)
  } finally {
    clearInterval(timer)
    await Promise.all(inFlight)
  }

  const times = failures.map((failure) => failure.at)
  const causes = [...new Set(failures.map((failure) => failure.cause))].join(', ')
  const measured: Report['measured'] = [
    ['Requêtes envoyées', sent],
    ['Requêtes en échec', failures.length + (causes ? ` (${causes})` : '')],
    ['Fenêtre des échecs (s)', times.length ? seconds(Math.min(...times), Math.max(...times)) : 0],
    ['Reprise : de la panne aux copies de nouveau toutes prêtes (s)', seconds(disruptedAt, recoveredAt)],
  ]
  return { measured, passed: failures.length === 0, disruptedAt, recoveredAt, lastFailureAt: Math.max(0, ...times) }
}

const databasePods = async () =>
  (
    await readJson<{ items: { metadata: { uid: string }; status: { conditions?: { type: string; status: string }[] } }[] }>([
      'get',
      'pods',
      '-l',
      'app.kubernetes.io/name=postgresql',
    ])
  ).items

/** Vrai quand un nouveau pod de base, le catalogue entier et la lecture publique sont de retour. */
async function isBack(previousUid: string): Promise<boolean> {
  const replaced = (await databasePods()).some(
    (pod) =>
      pod.metadata.uid !== previousUid &&
      pod.status.conditions?.some((condition) => condition.type === 'Ready' && condition.status === 'True'),
  )
  if (!replaced) return false
  const catalog = await readJson<{ spec: { replicas: number }; status: { readyReplicas?: number } }>([
    'get',
    'deployment',
    'catalog-service',
  ])
  if (catalog.status.readyReplicas !== catalog.spec.replicas) return false
  return catalogAnswers()
}

async function catalogAnswers(): Promise<boolean> {
  return (await call('/articles', { timeoutMs: REQUEST_TIMEOUT_MS }).catch(() => undefined))?.status === 200
}

/** Des dépôts, puis le seul pod de la base supprimé : l'application doit revenir sans intervention. */
async function loseDatabase(): Promise<Pick<Report, 'measured' | 'passed'>> {
  let deposits: Awaited<ReturnType<typeof deposit>> = { accepted: [], refused: 0 }
  const reads = await readWhile(
    async () => {
      const [before] = await databasePods()
      await kubectl(['delete', 'pod', 'postgresql-0'])
      const deadline = Date.now() + RECOVERY_DEADLINE_MS
      while (!(await isBack(before.metadata.uid))) {
        if (Date.now() > deadline) break
        await pause(1000)
      }
    },
    async () => {
      deposits = await deposit('panne-base')
    },
  )
  const backAfter = seconds(reads.disruptedAt, reads.recoveredAt)
  const lastFailureAfter = reads.lastFailureAt ? seconds(reads.disruptedAt, reads.lastFailureAt) : 0
  const stillBack = (await call('/articles')).status === 200
  const lost = stillBack ? await waitForAllVerdicts(deposits.accepted) : deposits.accepted.length
  const measured: Report['measured'] = [
    ['Dépôts tentés', DEPOSITS],
    ['Dépôts refusés', deposits.refused],
    ['Dépôts perdus (disparus ou sans verdict)', lost],
    ...reads.measured,
    ['De la suppression à la dernière lecture en échec (s)', lastFailureAfter],
    ['Lecture du catalogue après la scène', stillBack ? 'réussie' : 'en échec'],
  ]
  const limit = MAX_OUTAGE_MS / 1000
  const passed = stillBack && deposits.refused === 0 && lost === 0 && backAfter < limit && lastFailureAfter < limit
  return { measured, passed }
}

/** Des verdicts arrivent pendant que la base est arrêtée : ils doivent tous être appliqués à son retour. */
async function screenWithoutDatabase(): Promise<Pick<Report, 'measured' | 'passed'>> {
  let deposits: Awaited<ReturnType<typeof deposit>>
  await stopModeration()
  try {
    deposits = await deposit('base-arretee')
    await pause(2000) // l'outbox envoie les dépôts à RabbitMQ avant la coupure
    await scale('statefulset/postgresql', 0)
    await waitNoPod('postgresql')
  } finally {
    await startModeration()
  }
  await pause(DATABASE_STOP_MS)
  const restartedAt = Date.now()
  await scale('statefulset/postgresql', 1)
  await waitRollout('statefulset/postgresql')
  // Le catalogue ne se redit prêt qu'à sa sonde suivante : avant, l'entrée répond 503.
  const deadline = restartedAt + RECOVERY_DEADLINE_MS
  while (!(await catalogAnswers()) && Date.now() < deadline) await pause(1000)
  const lost = await waitForAllVerdicts(deposits.accepted)
  const measured: Report['measured'] = [
    ['Dépôts tentés', DEPOSITS],
    ['Dépôts refusés', deposits.refused],
    ['Dépôts perdus (sans verdict)', lost],
    ['Base arrêtée pendant que les verdicts arrivent (s)', DATABASE_STOP_MS / 1000],
    ['Reprise : du retour de la base au dernier verdict (s)', seconds(restartedAt)],
  ]
  return { measured, passed: deposits.refused === 0 && lost === 0 }
}

const SCENES: Record<string, () => Promise<Report>> = {
  moderation: async () => ({
    broken: '`moderation-service` arrêté (0 copie) pendant des dépôts.',
    expected: 'Dépôts acceptés et gardés « en contrôle », puis tous contrôlés au redémarrage (US1.4, NF2).',
    ...(await depositWhileDown('panne-controle', stopModeration, startModeration)),
  }),
  rabbitmq: async () => ({
    broken: 'RabbitMQ arrêté (0 copie) pendant des dépôts.',
    expected: 'Dépôts acceptés (outbox), puis tous contrôlés après le retour du courtier (NF2).',
    ...(await depositWhileDown(
      'panne-courtier',
      async () => {
        await scale('statefulset/rabbitmq', 0)
        await waitNoPod('rabbitmq')
      },
      async () => {
        await scale('statefulset/rabbitmq', 1)
        await waitRollout('statefulset/rabbitmq')
      },
    )),
  }),
  pod: async () => ({
    broken: 'Un pod du catalogue supprimé pendant des lectures.',
    expected: 'Aucune requête en échec, un nouveau pod prend sa place (NF3).',
    ...(await readWhile(async () => {
      const [victim] = await podNames('catalog-service')
      await kubectl(['delete', 'pod', victim])
      await waitRollout('deployment/catalog-service')
    })),
  }),
  rollout: async () => ({
    broken: 'Redéploiement du catalogue (`rollout restart`) pendant des lectures.',
    expected: 'Aucune requête en échec pendant le remplacement des pods (NF3).',
    ...(await readWhile(async () => {
      await kubectl(['rollout', 'restart', 'deployment/catalog-service'])
      await waitRollout('deployment/catalog-service')
    })),
  }),
  database: async () => ({
    broken: 'Le pod de PostgreSQL (une seule copie) supprimé pendant des lectures, juste après des dépôts.',
    expected: `Erreurs admises pendant la coupure, retour complet en moins de ${MAX_OUTAGE_MS / 1000} s sans intervention, aucun dépôt perdu.`,
    ...(await loseDatabase()),
  }),
  'database-stopped': async () => ({
    broken: 'PostgreSQL arrêté une minute (0 copie), pendant que les verdicts arrivent.',
    expected: 'Tous les verdicts appliqués après son retour, aucun article bloqué « en contrôle » (NF2).',
    ...(await screenWithoutDatabase()),
  }),
}

const wanted = process.argv.slice(2)
const names = wanted.length > 0 ? wanted : Object.keys(SCENES)
const unknown = names.filter((name) => !SCENES[name])
if (unknown.length > 0) {
  console.error(`Scène inconnue : ${unknown.join(', ')}. Scènes : ${Object.keys(SCENES).join(', ')}.`)
  process.exit(2)
}

const output = ['# Pannes provoquées', '', `Date : ${new Date().toISOString()}. Adresse : ${env.publicUrl}.`, '']
let failed = 0
for (const name of names) {
  console.log(`== ${name}`)
  let report: Report
  try {
    report = await SCENES[name]()
  } catch (error) {
    report = { broken: name, expected: 'La scène se joue en entier.', measured: [['Erreur', (error as Error).message]], passed: false }
  }
  if (!report.passed) failed++
  const verdict = report.passed ? 'RÉUSSI' : 'ÉCHOUÉ'
  const section = [
    `## ${name} : ${verdict}`,
    '',
    `- Ce qu’on casse : ${report.broken}`,
    `- Ce qu’on attend : ${report.expected}`,
    '',
    '| Mesure | Valeur |',
    '|---|---|',
    ...report.measured.map(([label, value]) => `| ${label} | ${value} |`),
    '',
  ]
  output.push(...section)
  console.log(section.slice(4).join('\n') + `\nVerdict : ${verdict}`)
}

const directory = `${import.meta.dirname}/../../reports/resilience`
mkdirSync(directory, { recursive: true })
writeFileSync(`${directory}/summary.md`, output.join('\n'))
process.exitCode = failed > 0 ? 1 : 0

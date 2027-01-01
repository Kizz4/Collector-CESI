// Ce que les essais lisent et changent dans le cluster. Chaque commande nomme le profil.
import { execFile } from 'node:child_process'
import { env, pause } from './env.ts'

const ROLLOUT_TIMEOUT_S = 300

export function kubectl(args: string[], input?: string): Promise<string> {
  const profile = env.clusterProfile
  return new Promise((resolve, reject) => {
    const child = execFile(
      'minikube',
      ['kubectl', '-p', profile, '--', '--context', profile, '-n', env.namespace, ...args],
      { maxBuffer: 16 * 1024 * 1024 },
      (error, stdout, stderr) => (error ? reject(new Error(`kubectl ${args.join(' ')} : ${stderr}`)) : resolve(stdout)),
    )
    child.stdin?.end(input ?? '')
  })
}

export const readJson = async <T>(args: string[]): Promise<T> =>
  JSON.parse(await kubectl([...args, '-o', 'json'])) as T

export const scale = (resource: string, replicas: number) =>
  kubectl(['scale', resource, `--replicas=${replicas}`])

export const waitRollout = (resource: string) =>
  kubectl(['rollout', 'status', resource, `--timeout=${ROLLOUT_TIMEOUT_S}s`])

export async function podNames(app: string): Promise<string[]> {
  const pods = await readJson<{ items: { metadata: { name: string } }[] }>([
    'get',
    'pods',
    '-l',
    `app.kubernetes.io/name=${app}`,
  ])
  return pods.items.map((pod) => pod.metadata.name)
}

export async function waitNoPod(app: string, timeoutMs = 90_000): Promise<void> {
  const deadline = Date.now() + timeoutMs
  while ((await podNames(app)).length > 0) {
    if (Date.now() > deadline) throw new Error(`Les pods de ${app} sont toujours là`)
    await pause(1000)
  }
}

/** Arrête le contrôle. Le HPA ne relève pas un déploiement mis à 0 : il se met en retrait. */
export async function stopModeration(): Promise<void> {
  await scale('deployment/moderation-service', 0)
  await waitNoPod('moderation-service')
}

/** Remet le contrôle au nombre minimal de copies de son HPA, qui reprend alors la main. */
export async function startModeration(): Promise<void> {
  const minReplicas = Number(
    await kubectl(['get', 'hpa', 'moderation-service', '-o', 'jsonpath={.spec.minReplicas}']),
  )
  await scale('deployment/moderation-service', minReplicas || 1)
  await waitRollout('deployment/moderation-service')
}

/** Nombre de lignes de la table `article` portant ce titre : ce que l'API ne peut pas dire. */
export async function countArticles(title: string): Promise<number> {
  // Le titre passe en variable psql : il n'est jamais collé dans la requête.
  const output = await kubectl(
    ['exec', '-i', 'postgresql-0', '--', 'sh', '-c', 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tA -v title="$1"', 'psql', title],
    "select count(*) from article where title = :'title';\n",
  )
  return Number(output.trim())
}

// Ce que les scripts shell (cluster-env.sh) donnent aux essais. Rien n'a de valeur par défaut : les
// réglages du cluster n'existent qu'à un endroit, infra/cluster/cluster-settings.sh.
function required(name: string): string {
  const value = process.env[name]
  if (!value) throw new Error(`Variable ${name} absente : lancer l'essai par son run.sh.`)
  return value
}

export const env = {
  get publicUrl() {
    return required('PUBLIC_URL')
  },
  /** Lu dans les Secrets du cluster : un pour l'admin, un commun aux autres comptes de démonstration. */
  passwordOf(username: string) {
    return required(username === ACCOUNTS.admin ? 'DEMO_ADMIN_PASSWORD' : 'DEMO_PASSWORD')
  },
  get clusterProfile() {
    return required('CLUSTER_PROFILE')
  },
  get namespace() {
    return required('APP_NAMESPACE')
  },
}

export const ACCOUNTS = {
  seller: 'camille',
  otherSeller: 'lou',
  buyer: 'sacha',
  admin: 'admin-collector',
} as const

export const pause = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

/** Suite de lettres seulement : des chiffres dans un titre pourraient passer pour un téléphone. */
export function letters(length = 8): string {
  return Array.from(crypto.getRandomValues(new Uint8Array(length)), (byte) => String.fromCharCode(97 + (byte % 26))).join('')
}

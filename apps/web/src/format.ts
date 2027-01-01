const euros = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' })
const day = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' })

export const formatPrice = (amount: number) => euros.format(amount)
export const formatDate = (iso: string) => day.format(new Date(iso)).replace(/^1 /, '1er ')

/** « 12,50 » ou « 12.50 » ; NaN si ce n'est pas un montant à deux décimales au plus. */
export function parseAmount(text: string): number {
  const normalized = text.trim().replace(',', '.')
  return /^-?\d+(\.\d{1,2})?$/.test(normalized) ? Number(normalized) : Number.NaN
}

// Tous les textes du site. Les clés des erreurs, états et raisons sont les codes de l'API.
import type { components } from './api/generated/catalog'

type Status = components['schemas']['ArticleStatus']
type Reason = components['schemas']['ReasonCode']

const plural = (count: number, one: string, many: string) => `${count} ${count > 1 ? many : one}`

const statuses: Record<Status, string> = {
  PENDING_SCREENING: 'En contrôle',
  ONLINE: 'En ligne',
  REJECTED: 'Refusé',
  NEEDS_REVIEW: 'À vérifier',
}

const reasons: Record<Reason, string> = {
  EMAIL_FOUND: 'Le titre ou la description contient une adresse e-mail.',
  PHONE_FOUND: 'Le titre ou la description contient un numéro de téléphone.',
  DESCRIPTION_TOO_SHORT: 'La description fait moins de 50 caractères.',
  PRICE_ABOVE_CEILING: 'Le prix dépasse le plafond de la catégorie.',
  CATEGORY_WITHOUT_CEILING: 'La catégorie n’a pas encore de plafond de prix.',
}

const fieldErrors: Record<string, string> = {
  REQUIRED: 'Ce champ est obligatoire.',
  TOO_SHORT: 'Ce texte est trop court.',
  TOO_LONG: 'Ce texte est trop long.',
  OUT_OF_RANGE: 'Cette valeur n’est pas acceptée.',
  UNKNOWN_CATEGORY: 'Cette catégorie n’existe pas.',
  TOO_FEW_PHOTOS: 'Ajoutez au moins 2 photos.',
  TOO_MANY_PHOTOS: 'Pas plus de 6 photos.',
  NOT_AN_IMAGE: 'Ce fichier n’est pas une image JPEG ou PNG.',
  FILE_TOO_LARGE: 'Ce fichier dépasse 5 Mo.',
  IMAGE_TOO_LARGE: 'Cette image a trop de pixels.',
  NOT_A_NUMBER: 'Saisissez un montant en euros, par exemple 12,50.',
}

const problems: Record<string, string> = {
  ARTICLE_NOT_FOUND: 'Article introuvable.',
  NOT_ARTICLE_OWNER: 'Cet article appartient à un autre vendeur.',
  ARTICLE_NOT_REJECTED: 'Seul un article refusé peut être corrigé.',
  ARTICLE_NOT_IN_REVIEW: 'Cet article a déjà été traité.',
  ARTICLE_NOT_ONLINE: 'Cet article n’est plus en vitrine.',
}

const statusProblems: Record<number, string> = {
  401: 'Votre connexion a expiré. Reconnectez-vous.',
  403: 'Vous n’avez pas le droit de faire cela.',
  404: 'Introuvable.',
  409: 'L’article a changé entre-temps. Rechargez la page.',
  413: 'L’envoi est trop lourd : 5 Mo par photo au maximum.',
  429: 'Trop de demandes à la suite. Attendez un instant puis réessayez.',
}

const unexpected = 'Le service ne répond pas. Réessayez dans un instant.'

export const messages = {
  app: {
    name: 'Collector.shop',
    tagline: 'La vitrine des objets de collection du quotidien',
    skipLink: 'Aller au contenu',
    footer: 'Prototype d’étude. Aucun achat ni paiement.',
  },
  nav: {
    label: 'Menu principal',
    catalog: 'Catalogue',
    sell: 'Déposer',
    mine: 'Mes articles',
    review: 'À vérifier',
    login: 'Se connecter',
    logout: 'Se déconnecter',
  },
  common: {
    loading: 'Chargement…',
    retry: 'Réessayer',
  },
  auth: {
    needed: 'Connexion nécessaire',
    neededText: 'Connectez-vous pour accéder à cette page.',
    forbidden: 'Accès réservé',
    forbiddenRole: { SELLER: 'Cette page est réservée aux vendeurs.', ADMIN: 'Cette page est réservée à l’administration.' },
    checking: 'Vérification de la connexion…',
    returning: 'Retour de connexion…',
    failed: 'La connexion n’a pas abouti.',
  },
  catalog: {
    title: 'La vitrine',
    filterLabel: 'Filtrer par catégorie',
    all: 'Tout',
    empty: 'Aucun article en vitrine pour le moment.',
    emptyCategory: 'Aucun article dans cette catégorie pour le moment.',
    seeAll: 'Voir tout le catalogue',
    count: (count: number) => plural(count, 'article', 'articles'),
    pagination: 'Pages du catalogue',
    previous: 'Précédent',
    next: 'Suivant',
    page: (page: number, total: number) => `Page ${page} sur ${total}`,
  },
  article: {
    back: 'Retour au catalogue',
    notFound: 'Article introuvable',
    notFoundText: 'Cet article n’existe pas ou n’est plus en vitrine.',
    price: 'Prix',
    shipping: 'Frais de port',
    freeShipping: 'Port offert',
    shippingCost: (amount: string) => `+ ${amount} de port`,
    seller: 'Vendeur particulier',
    publishedAt: (date: string) => `En vitrine depuis le ${date}`,
    description: 'Description',
    photos: 'Photos',
    photoAlt: (title: string, index: number) => `${title}, photo ${index}`,
    showPhoto: (index: number) => `Afficher la photo ${index}`,
  },
  form: {
    sellTitle: 'Déposer un article',
    sellIntro: 'Votre article est contrôlé automatiquement avant d’entrer en vitrine.',
    editTitle: 'Corriger un article refusé',
    title: 'Titre',
    category: 'Catégorie',
    chooseCategory: 'Choisir une catégorie',
    price: 'Prix (€)',
    shippingCost: 'Frais de port (€)',
    priceHint: 'Port non compris.',
    shippingHint: '0 si le port est offert.',
    description: 'Description',
    descriptionHint: 'Au moins 50 caractères. Ni e-mail ni numéro de téléphone.',
    characters: (count: number) => plural(count, 'caractère', 'caractères'),
    photos: 'Photos',
    photosHint: '2 à 6 images JPEG ou PNG, 5 Mo chacune au maximum. La première sert de couverture.',
    photosAdd: 'Ajouter des photos',
    noPreview: 'Pas d’aperçu',
    photosReplace: 'Choisissez de nouveau les photos : elles remplacent les précédentes.',
    currentPhotos: 'Photos actuelles',
    selected: (count: number) => plural(count, 'photo choisie', 'photos choisies'),
    preview: (name: string) => `Aperçu de ${name}`,
    remove: 'Retirer',
    removePhoto: (name: string) => `Retirer ${name}`,
    submit: 'Envoyer au contrôle',
    resubmit: 'Renvoyer au contrôle',
    sending: 'Envoi en cours…',
    cancel: 'Annuler',
    summary: (count: number) => `${plural(count, 'erreur', 'erreurs')} à corriger.`,
    refusedBecause: 'Pourquoi l’article a été refusé',
    notRejected: 'Seul un article refusé peut être corrigé.',
  },
  mine: {
    title: 'Mes articles',
    empty: 'Vous n’avez pas encore déposé d’article.',
    emptyAction: 'Déposer mon premier article',
    submitted: 'Article enregistré. Le contrôle est en cours, cette page se met à jour toute seule.',
    checking: 'Contrôle en cours, le résultat s’affiche ici sans recharger la page.',
    submittedAt: (date: string) => `Déposé le ${date}`,
    attempt: (revision: number) => `Envoi n° ${revision}`,
    reasons: 'Motif',
    adminComment: 'Motif de l’administrateur',
    waitingReview: 'Un administrateur va regarder cet article.',
    correct: 'Corriger',
    see: 'Voir en vitrine',
    changed: (title: string, status: string) => `${title} : ${status}.`,
  },
  review: {
    title: 'Articles à vérifier',
    intro: 'Seuls les cas douteux arrivent ici, du plus ancien au plus récent.',
    empty: 'Rien à vérifier. Le contrôle automatique a tout traité.',
    reasons: 'Raison du doute',
    seller: (name: string) => `Vendeur particulier : ${name}`,
    comment: 'Motif du refus',
    commentHint: 'Obligatoire pour refuser, 5 à 500 caractères. Le vendeur le lira.',
    approve: 'Accepter',
    reject: 'Refuser',
    approved: (title: string) => `${title} est en ligne.`,
    rejected: (title: string) => `${title} est refusé.`,
    approveLabel: (title: string) => `Accepter ${title}`,
    rejectLabel: (title: string) => `Refuser ${title}`,
  },
  withdrawal: {
    title: 'Retirer de la vente',
    comment: 'Motif du retrait',
    commentHint: 'Obligatoire, 5 à 500 caractères. Le vendeur le lira.',
    submit: 'Retirer de la vente',
    done: (title: string) => `${title} est retiré de la vente.`,
  },
  notFound: { title: 'Page introuvable', text: 'Cette adresse ne mène à rien.' },
  statuses,
  reasons,
  fieldError: (code: string) => fieldErrors[code] ?? 'Saisie refusée.',
  problem: (status: number, code?: string) =>
    (code && problems[code]) || statusProblems[status] || unexpected,
}

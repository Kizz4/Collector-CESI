// Images PNG écrites à la main pour les essais : aucun fichier binaire dans le dépôt.
import { crc32, deflateSync } from 'node:zlib'

const SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])

function chunk(type: string, data: Buffer): Buffer {
  const body = Buffer.concat([Buffer.from(type, 'latin1'), data])
  const framed = Buffer.alloc(body.length + 8)
  framed.writeUInt32BE(data.length, 0)
  body.copy(framed, 4)
  framed.writeUInt32BE(crc32(body), body.length + 4)
  return framed
}

/**
 * Damier de deux couleurs, décalé selon `variant`. `level` 0 ne compresse pas : la taille du
 * fichier vaut alors environ largeur x hauteur x 3 octets.
 */
export function png(width: number, height: number, variant = 0, level = 9): Buffer {
  const colors = [
    [0xa8, 0x32, 0x1a],
    [0xf7, 0xf1, 0xe3],
    [0x2f, 0x5d, 0x62],
  ]
  const raw = Buffer.alloc((width * 3 + 1) * height)
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const color = colors[(Math.floor(x / 40) + Math.floor(y / 40) + variant) % colors.length]
      raw.set(color, y * (width * 3 + 1) + 1 + x * 3)
    }
  }
  const header = Buffer.alloc(13)
  header.writeUInt32BE(width, 0)
  header.writeUInt32BE(height, 4)
  header.set([8, 2, 0, 0, 0], 8) // 8 bits, couleurs RVB
  return Buffer.concat([
    SIGNATURE,
    chunk('IHDR', header),
    chunk('IDAT', deflateSync(raw, { level })),
    chunk('IEND', Buffer.alloc(0)),
  ])
}

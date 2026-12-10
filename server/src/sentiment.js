/**
 * Very small Russian/English sentiment engine.
 * It is intentionally a stem lexicon, not ML: fast, predictable, offline.
 * Used to drive friendship chemistry, per-side "vibes" and streak events.
 */

const POS = [
  'любл', 'обожа', 'уважа', 'спасиб', 'благодар', 'друж', 'друг', 'подруг',
  'лучш', 'молод', 'умниц', 'крут', 'супер', 'класс', 'топ', 'респект',
  'обним', 'скуча', 'гуля', 'погул', 'прогул', 'игра', 'поигра', 'красив',
  'мил', 'хорош', 'приятн', 'рад', 'счаст', 'сердц', 'целу', 'родн', 'брат',
  'сестр', 'поддерж', 'верю', 'горжусь', 'талант', 'потряс', 'офиген', 'кайф',
  'лайк', 'нежн', 'забот', 'помог', 'помощ', 'согласен', 'правильно',
  'интересн', 'весел', 'смешн', 'балдеж', 'огон', 'шедевр', 'гений', 'золот',
  'дорог', 'ценю', 'искрен', 'честн', 'надежн', 'тепл', 'светл', 'добр',
  'сильн', 'смел', 'храбр', 'стильн', 'обая', 'харизм', 'вдохнов', 'восхищ',
  'признат', 'извини', 'прости', 'давай', 'го', 'гоу', 'погнали', 'встрет',
  'созвон', 'позвон', 'подар', 'поздрав', 'ура', 'прекрасн', 'чудесн',
  'блеск', 'шикар', 'вау', 'браво', 'молодчин', 'договорил',
  'love', 'thanks', 'thank', 'best', 'great', 'nice', 'cool', 'awesome',
]

const NEG = [
  'дурак', 'идиот', 'туп', 'глуп', 'нахуй', 'нахер', 'нафиг', 'хуй', 'сука',
  'бля', 'гандон', 'мразь', 'урод', 'дебил', 'заткн', 'отвал', 'ненавиж',
  'надоел', 'бесит', 'достал', 'лох', 'чмо', 'козел', 'сволоч', 'гад',
  'дрян', 'позор', 'униж', 'предател', 'измен', 'вреш', 'сдохни', 'отстань',
  'блок', 'игнор', 'токсик', 'мерзк', 'противн', 'отврат', 'скучн', 'жалк',
  'слабак', 'ничтожеств', 'выродок', 'тварь', 'крыса',
  'hate', 'stupid', 'idiot', 'trash', 'suck', 'loser', 'shut',
]

const HARD_NEG = ['нахуй', 'нахер', 'хуй', 'сука', 'бля', 'гандон', 'мразь', 'сдохни', 'тварь']

const NEGATORS = new Set(['не', 'ни', 'без', 'нет', 'not'])
const INVITE = new Set(['го', 'гоу', 'давай', 'погнали', 'пойдем', 'пойдём'])
const ACTIVITY = ['гуля', 'погул', 'прогул', 'игра', 'поигра', 'встрет', 'созвон', 'позвон', 'кино', 'кофе']

const norm = (text) =>
  String(text || '')
    .toLowerCase()
    .replace(/ё/g, 'е')
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim()

/** A stem matches a word if the word starts with it (or contains it, for long stems). */
function tokenMatches(token, stem) {
  if (token.startsWith(stem)) return true
  return stem.length >= 5 && token.includes(stem)
}

/**
 * @returns {{ score: number, raw: number, pos: number, neg: number, hard: boolean }}
 * score is in [-1, 1].
 */
export function analyze(text) {
  const tokens = norm(text).split(' ').filter(Boolean)
  if (tokens.length === 0) return { score: 0, raw: 0, pos: 0, neg: 0, hard: false }

  let pos = 0
  let neg = 0
  let hard = false

  for (let i = 0; i < tokens.length; i++) {
    const token = tokens[i]
    let p = 0
    let n = 0
    let tokenHard = false

    for (const stem of POS) if (tokenMatches(token, stem)) p++
    for (const stem of NEG) {
      if (tokenMatches(token, stem)) {
        n++
        if (HARD_NEG.includes(stem)) tokenHard = true
      }
    }

    const negated = i > 0 && NEGATORS.has(tokens[i - 1])
    if (negated) {
      const swap = p
      p = n
      n = swap
      tokenHard = false
    }

    pos += p
    neg += n
    if (tokenHard) hard = true
  }

  // "го гулять" / "давай поиграем" is a warm invitation even without adjectives
  const inviting = tokens.some((t) => INVITE.has(t))
  const activity = tokens.some((t) => ACTIVITY.some((a) => tokenMatches(t, a)))
  if (inviting && activity) pos += 2

  const raw = pos - neg
  const score = Math.max(-1, Math.min(1, raw / 2.5))
  return { score: Math.round(score * 100) / 100, raw, pos, neg, hard }
}

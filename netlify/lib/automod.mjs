const STRONG = [
  // Deutsch
  'hurensohn', 'hurensoehn', 'huensohn', 'fotze',
  'wichser', 'missgeburt', 'schlampe', 'kanake',
  'spast', 'arschloch', 'schwuchtel', 'bastard',
  'drecksau', 'drecksschwein', 'hundesohn',
  'hurentochter', 'vollidiot', 'dummkopf',
  'arschficker', 'fickfehler', 'dreckspack',
  'arschgeige', 'scheisskopf', 'scheisskerl',
  'scheisskind', 'fickdich', 'fick', 'vergewaltig',

  // Englisch
  'motherfucker', 'motherfuck', 'asshole',
  'dickhead', 'dumbass', 'shithead', 'bullshit',
  'jackass', 'sonofabitch', 'dipshit',
  'dickface', 'bitch', 'faggot', 'retard',
  'nigger', 'nigga', 'cunt', 'fuck',
  'slut', 'whore', 'bastard',

  // Diskriminierung und Extremismus
  'heilhitler', 'siegheil', 'killyourself',
  'bringdichum'
];

const WHOLE = [
  'kys', 'hs', 'nazi', 'nutte', 'hure',
  'penis', 'porn', 'porno', 'sex',
  'idiot', 'trottel', 'depp', 'loser',
  'noob', 'stfu'
];

const LEET = {
  0: 'o', 1: 'i', 3: 'e', 4: 'a',
  5: 's', 7: 't', '@': 'a', $: 's',
  '!': 'i', '€': 'e'
};

const plain = s => s.toLowerCase()
  .replace(/ß/g, 'ss')
  .normalize('NFKD')
  .replace(/\p{M}/gu, '');

const pattern = (word, whole = false) =>
  new RegExp(
    '(?<![a-z])' +
    [...word].map(c => c + '+').join('[^a-z]{0,3}') +
    (whole ? '(?![a-z])' : '')
  );

export function clean(raw) {
  return String(raw ?? '')
    .normalize('NFKC')
    .replace(/[\p{Cc}\p{Cf}\p{Co}§]/gu, '')
    .replace(/\s+/g, ' ')
    .replace(/(.)\1{5,}/gu, '$1$1$1')
    .trim()
    .slice(0, 200);
}

export function check(text, extra = []) {
  if (/(?!\p{Script=Latin})\p{L}/u.test(text))
    return 'Nur lateinische Buchstaben erlaubt.';

  const t = plain(text);

  if (
    /\b\d{1,3}(\.\d{1,3}){3}\b/.test(t) ||
    /https?:|www\.|discord\.gg/.test(t)
  ) return 'Links und Serveradressen sind nicht erlaubt.';

  const variants = [
    t,
    t.replace(/[013457@$!€]/g, c => LEET[c])
  ];

  const rules = [
    ...STRONG.map(w => pattern(w)),
    ...WHOLE.map(w => pattern(w, true)),
    ...extra.map(w =>
      pattern(plain(w).replace(/[^a-z]/g, ''), true)
    )
  ];

  return rules.some(r =>
    variants.some(v => r.test(v))
  ) ? 'Your message contains prohibited language!' : null;
}

export function softenCaps(text) {
  const letters = text.match(/\p{L}/gu) ?? [];

  return letters.length > 8 &&
    letters.filter(c => c !== c.toLowerCase()).length >
    letters.length * 0.7
      ? text.toLowerCase()
      : text;
}

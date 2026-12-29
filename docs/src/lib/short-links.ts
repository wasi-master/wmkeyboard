/**
 * Short links: `https://wmkeyboard.app/Of` for
 * `wmkeyboard://settings/emoji?setting=langemoji_emoji_row_title`.
 *
 * Every screen and row a link can name has a number, its place in the
 * append-only list app/src/main/link-codes.txt (written by
 * scripts/extract-link-codes.mjs). A code is that number written with an
 * uppercase letter first and base64url after it: 26 one-character codes, 1,664
 * of two characters, 106,496 of three. Nothing is looked up on a server, and
 * the same target always gets the same code.
 *
 * The first letter is always A to Z so that a code can sit straight after the
 * host. The app claims every path starting with a capital as an App Link, and
 * the site has no page whose path starts with one. The same code also works
 * after `/o/` and after `/open/`:
 *
 *   https://wmkeyboard.app/Of            a screen or row on its own
 *   https://wmkeyboard.app/o/Of          the same
 *   https://wmkeyboard.app/open/Of       the same
 *   https://wmkeyboard.app/o/Xy/en_US    a screen whose route takes arguments
 *
 * After the code come the target's own segments, by kind:
 *
 *   r <route>          one per `{arg}` in the route, as the link would carry it
 *   s <route> <name>   the same
 *   k addons           none
 *   k repo             the repository address without `https://`
 *   k addon            the addon id, then the repository address
 *   k official         the addon id, in the official repository
 *   k community        the addon id, in the community repository
 *   k theme, k layout, k snippets, k settings
 *                      none: the thing itself follows the #, which a browser
 *                      never sends. ShareLink.kt has its format; this site only
 *                      hands it on. The app writes these with a small letter in
 *                      place of a code, /t /l /n /s, which is shorter still.
 *   k link             any wmkeyboard:// address without its scheme, query
 *                      included: the form every other link falls back to
 *
 * A query on any other kind is ignored, so a tracker's `?fbclid=` harms
 * nothing. `since=` is not carried: this site dates every target itself
 * (settings-since.ts), and an app too old to know a code knows the code is
 * newer than it is, which is the one thing `since=` was there to tell it.
 *
 * The app's half is ShortLinks.kt (app/src/main/java/.../app/). Change one,
 * change the other: ShortLinksTest checks the app against the examples here.
 */
import { explain, SCHEME, shareLink, type ShareKind } from './deep-links';

/** The host short links are made on: the shortest one the site has. */
export const SHORT_SITE = 'https://wmkeyboard.app';

/** The official addon repository, as the app's AddonStore.SEED_URL spells it. */
export const OFFICIAL_REPO = 'https://github.com/wasi-master/wmkeyboard-addon-repository';

/** Where people's own themes and layouts are published, as AddonStore.COMMUNITY_URL spells it. */
export const COMMUNITY_REPO = 'https://github.com/wasi-master/wmkeyboard-community-addons';

const FIRST = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
const REST = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
/** Five characters is over 400 million codes; anything longer is not one. */
const MAX_LENGTH = 5;

/** The paths of links that hold the thing itself: `ShareLink.Kind.path` in the app. */
export const SHARE_PATHS: Record<string, ShareKind> = { t: 'theme', l: 'layout', n: 'snippets', s: 'settings' };

/** The code for list position [n], from 0. */
export function codeFor(n: number): string {
	let length = 1;
	let size = FIRST.length;
	while (n >= size) {
		n -= size;
		size *= REST.length;
		length++;
	}
	const tail = REST.length ** (length - 1);
	let rest = n % tail;
	let out = '';
	for (let i = 1; i < length; i++) {
		out = REST[rest % REST.length] + out;
		rest = Math.floor(rest / REST.length);
	}
	return FIRST[Math.floor(n / tail)] + out;
}

/** The list position [code] names, or null when it is not a code at all. */
export function positionOf(code: string): number | null {
	if (code.length < 1 || code.length > MAX_LENGTH) return null;
	const first = FIRST.indexOf(code[0]!);
	if (first < 0) return null;
	let value = first;
	for (const c of code.slice(1)) {
		const d = REST.indexOf(c);
		if (d < 0) return null;
		value = value * REST.length + d;
	}
	let before = 0;
	let size = FIRST.length;
	for (let i = 1; i < code.length; i++) {
		before += size;
		size *= REST.length;
	}
	return before + value;
}

export interface CodeTable {
	/** Code lines in order: `r typing`, `s emoji langemoji_emoji_row_title`, `-`. */
	keys: string[];
	/** Key to position, for making codes. */
	index: Map<string, number>;
	/** Row name to the positions of `s` keys naming it on a screen with no argument. */
	byName: Map<string, number[]>;
}

export function parseTable(text: string): CodeTable {
	const keys = text.split('\n').filter((line) => line.length > 0 && !line.startsWith('#'));
	const index = new Map<string, number>();
	const byName = new Map<string, number[]>();
	keys.forEach((key, i) => {
		if (key === '-' || index.has(key)) return;
		index.set(key, i);
		const s = /^s ([^ {]+) (\S+)$/.exec(key);
		if (s) byName.set(s[2]!, [...(byName.get(s[2]!) ?? []), i]);
	});
	return { keys, index, byName };
}

/* ---------- reading ---------- */

export type Decoded = { link: string } | { newer: true };

/**
 * The path segments after the host that make a short link, or null when
 * [pathname] is not one: `/Of`, `/o/Of`, `/open/Of/en_US`. Still
 * percent-encoded, the way they are carried on.
 */
export function shortSegments(pathname: string): string[] | null {
	let rest: string;
	if (/^\/o\//.test(pathname)) rest = pathname.slice(3);
	else if (/^\/open\//i.test(pathname)) rest = pathname.slice(6);
	else if (/^\/[A-Z]/.test(pathname)) rest = pathname.slice(1);
	else if (/^\/[a-z]\/?$/.test(pathname) && pathname[1]! in SHARE_PATHS) return [pathname[1]!];
	else return null;
	const segments = rest.split('/');
	while (segments.length && segments[segments.length - 1] === '') segments.pop();
	if (!segments.length || segments.some((s) => s === '')) return null;
	return positionOf(segments[0]!) === null ? null : segments;
}

function decodePart(raw: string): string | null {
	try {
		return decodeURIComponent(raw);
	} catch {
		return null;
	}
}

/** The repository address a run of segments spells, `https://` put back. */
function repoAddress(segments: string[]): string | null {
	const text = decodePart(segments.join('/'));
	return text ? `https://${text}` : null;
}

/**
 * The `wmkeyboard://` address [segments] name, `{ newer: true }` for a code
 * past the end of [table] (made by a newer list than this one), or null for
 * anything else. [query] is the short link's own, without `?`, and [fragment]
 * what follows its `#`.
 */
export function decodeShort(segments: string[], query: string, table: CodeTable, fragment = ''): Decoded | null {
	const shared = segments.length === 1 ? SHARE_PATHS[segments[0]!] : undefined;
	if (shared) return { link: shareLink(shared, fragment) };
	const position = positionOf(segments[0] ?? '');
	if (position === null) return null;
	if (position >= table.keys.length) return { newer: true };
	const key = table.keys[position]!;
	const args = segments.slice(1);
	const [kind, first, second] = key.split(' ');

	if (kind === 'r' || kind === 's') {
		const parts = first!.split('/');
		const holes = parts.filter((p) => p.startsWith('{')).length;
		if (args.length !== holes) return null;
		let next = 0;
		const route = parts.map((p) => (p.startsWith('{') ? args[next++]! : p)).join('/');
		const screen = route === 'home' && kind === 'r' ? '' : `/${route}`;
		return { link: `${SCHEME}://settings${screen}${kind === 's' ? `?setting=${second}` : ''}` };
	}
	if (kind !== 'k') return null;
	switch (first) {
		case 'addons':
			return args.length === 0 ? { link: `${SCHEME}://addons` } : null;
		case 'repo': {
			const address = args.length ? repoAddress(args) : null;
			return address ? { link: `${SCHEME}://repo?url=${encodeURIComponent(address)}` } : null;
		}
		case 'addon': {
			const id = args.length >= 2 ? decodePart(args[0]!) : null;
			const address = id ? repoAddress(args.slice(1)) : null;
			return id && address ? { link: addon(address, id) } : null;
		}
		case 'official': {
			const id = args.length === 1 ? decodePart(args[0]!) : null;
			return id ? { link: addon(OFFICIAL_REPO, id) } : null;
		}
		case 'community': {
			const id = args.length === 1 ? decodePart(args[0]!) : null;
			return id ? { link: addon(COMMUNITY_REPO, id) } : null;
		}
		case 'theme':
		case 'layout':
		case 'snippets':
		case 'settings':
			return args.length === 0 ? { link: shareLink(first, fragment) } : null;
		case 'link':
			return args.length ? { link: `${SCHEME}://${args.join('/')}${query ? `?${query}` : ''}` } : null;
	}
	return null;
}

function addon(address: string, id: string): string {
	return `${SCHEME}://addon?repo=${encodeURIComponent(address)}&id=${encodeURIComponent(id)}`;
}

/* ---------- writing ---------- */

/** A repository address as path segments: no scheme, and nothing a path would misread. */
function repoSegments(address: string): string | null {
	const m = /^https:\/\/(.+)$/i.exec(address.trim());
	if (!m) return null;
	return m[1]!
		.replace(/\/+$/, '')
		.split('/')
		.map((part) => encodeURIComponent(part))
		.join('/');
}

/**
 * The short form of [link], as the part after the host (`Of`, or
 * `o/Xy/en_US`, with any query), or null when [link] opens nothing. A link
 * the list has no code for still gets one, through `k link`.
 */
export function encodeShort(link: string, table: CodeTable): string | null {
	const x = explain(link);
	const code = (key: string) => {
		const n = table.index.get(key);
		return n === undefined ? null : codeFor(n);
	};
	const withArgs = (c: string | null, args: string[]) => (c === null ? null : args.length ? `o/${c}/${args.join('/')}` : c);

	let made: string | null = null;
	switch (x.kind) {
		case 'settings': {
			const route = x.route === 'home' ? 'home' : x.route;
			const filled = route.split('/');
			const holes = x.pattern.split('/').flatMap((p, i) => (p.startsWith('{') ? [filled[i]!] : []));
			const tail = x.setting ? ` ${x.setting}` : '';
			const kind = x.setting ? 's' : 'r';
			made = code(`${kind} ${route}${tail}`) ?? withArgs(code(`${kind} ${x.pattern}${tail}`), holes);
			break;
		}
		case 'setting': {
			const at = table.byName.get(x.setting);
			if (at?.length === 1) made = codeFor(at[0]!);
			break;
		}
		case 'addons':
			made = code('k addons');
			break;
		case 'repo': {
			const parts = repoSegments(x.input);
			made = parts ? withArgs(code('k repo'), [parts]) : null;
			break;
		}
		case 'addon': {
			const id = encodeURIComponent(x.id);
			if (x.input.trim().replace(/\/+$/, '') === OFFICIAL_REPO) made = withArgs(code('k official'), [id]);
			else if (x.input.trim().replace(/\/+$/, '') === COMMUNITY_REPO) made = withArgs(code('k community'), [id]);
			else {
				const parts = repoSegments(x.input);
				made = parts ? withArgs(code('k addon'), [id, parts]) : null;
			}
			break;
		}
		case 'share': {
			const path = Object.keys(SHARE_PATHS).find((p) => SHARE_PATHS[p] === x.what);
			made = path && x.data ? `${path}#${x.data}` : null;
			break;
		}
		case 'invalid':
		case 'nowhere':
			return null;
	}
	if (made) return made;
	// Everything else rides whole: the address, without its scheme.
	const body = link.trim().replace(/^wmkeyboard:(\/\/)?/i, '');
	const c = code('k link');
	return c && body ? `o/${c}/${body}` : null;
}

/** [link] as a short https address, or null when it opens nothing. */
export function shortUrl(link: string, table: CodeTable): string | null {
	const path = encodeShort(link, table);
	return path ? `${SHORT_SITE}/${path}` : null;
}

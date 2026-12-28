/**
 * GET /api/apk?abi=<arm64-v8a|armeabi-v7a|universal>: a redirect straight to
 * that APK of the latest release, so a download button needs no release page.
 * GET /api/apk: the same three files as JSON, with their sizes.
 *
 * The Install dialog used to ask api.github.com from the visitor's browser.
 * That API allows 60 requests an hour per IP address, and a mobile carrier
 * puts many phones behind one, so the lookup often failed and the button fell
 * back to a release page with some eighty files on it. This reads the release
 * page's own asset list instead, which has no such limit, and asks the API
 * only if GitHub changes that page.
 */
import { CORS, json } from '../_docs';

const REPO = 'wasi-master/wmkeyboard';
const RELEASES = `https://github.com/${REPO}/releases`;
const ABIS = ['arm64-v8a', 'armeabi-v7a', 'universal'] as const;
const TTL = 300;

type Abi = (typeof ABIS)[number];
type Apk = { url: string; bytes: number };
type Apks = Partial<Record<Abi, Apk>>;

const HEADERS = { 'User-Agent': 'wmkeyboard-docs' };
// Cloudflare's own fetch option, unknown to the standard RequestInit type.
const cached = (init: RequestInit = {}) =>
	({ headers: HEADERS, ...init, cf: { cacheTtl: TTL, cacheEverything: true } }) as RequestInit;

/**
 * The standard build for one CPU. `full` is the old edition token every
 * published name keeps. The ABI follows `-full-en-` directly, so this never
 * picks the `-boox-` or `-nointernet-` build beside it.
 */
const isStandard = (name: string, abi: Abi) => name.endsWith(`-full-en-${abi}.apk`);

const UNITS: Record<string, number> = { KB: 1024, MB: 1024 ** 2, GB: 1024 ** 3 };

/** The asset list GitHub's release page loads: one `<li>` per file, with its link and its size. */
export function parseAssets(html: string): Apks {
	const apks: Apks = {};
	for (const row of html.split('<li').slice(1)) {
		const path = row.match(/href="(\/[^"]+\/releases\/download\/[^"]+\.apk)"/)?.[1];
		const abi = path && ABIS.find((a) => isStandard(path, a));
		if (!abi) continue;
		const size = row.match(/>\s*([\d.]+) (KB|MB|GB)\s*</);
		apks[abi] = { url: `https://github.com${path}`, bytes: size ? Math.round(Number(size[1]) * UNITS[size[2]]) : 0 };
	}
	return apks;
}

async function fromReleasePage(): Promise<Apks> {
	const latest = await fetch(`${RELEASES}/latest`, cached({ redirect: 'manual' }));
	const tag = latest.headers.get('Location')?.match(/\/releases\/tag\/([^/?#]+)$/)?.[1];
	if (!tag) return {};
	const list = await fetch(`${RELEASES}/expanded_assets/${tag}`, cached());
	return list.ok ? parseAssets(await list.text()) : {};
}

async function fromApi(): Promise<Apks> {
	const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, cached());
	if (!res.ok) return {};
	const { assets = [] } = (await res.json()) as {
		assets?: { name: string; size: number; browser_download_url: string }[];
	};
	const apks: Apks = {};
	for (const abi of ABIS) {
		const asset = assets.find((a) => isStandard(a.name, abi));
		if (asset) apks[abi] = { url: asset.browser_download_url, bytes: asset.size };
	}
	return apks;
}

async function latestApks(): Promise<Apks> {
	for (const source of [fromReleasePage, fromApi]) {
		const apks = await source().catch((): Apks => ({}));
		if (ABIS.every((abi) => apks[abi])) return apks;
	}
	return {};
}

export const onRequestGet: PagesFunction = async ({ request }) => {
	const abi = new URL(request.url).searchParams.get('abi');
	if (abi !== null && !ABIS.includes(abi as Abi)) {
		return json({ error: `Pass one of ?abi=${ABIS.join(', ')}` }, { status: 400 });
	}

	const apks = await latestApks();
	const found = Object.keys(apks).length > 0;
	const cache = found ? `public, max-age=${TTL}` : 'no-store';
	if (abi === null) return json({ apks }, { status: found ? 200 : 503, headers: { 'Cache-Control': cache } });

	// With no file to name, the release page is still somewhere to get one.
	const target = apks[abi as Abi]?.url ?? `${RELEASES}/latest`;
	return new Response(null, { status: 302, headers: { ...CORS, Location: target, 'Cache-Control': cache } });
};

// Some download managers ask with HEAD before they fetch.
export const onRequestHead: PagesFunction = async (context) => {
	const { status, headers } = await onRequestGet(context);
	return new Response(null, { status, headers });
};

export const onRequestOptions: PagesFunction = async () => new Response(null, { status: 204, headers: CORS });

#!/usr/bin/env node
/**
 * Keeps the short-link code list current: app/src/main/link-codes.txt.
 *
 *   node scripts/extract-link-codes.mjs          append every new target
 *   node scripts/extract-link-codes.mjs --check  fail instead of writing
 *
 * A short link such as https://wmkeyboard.app/Of names a target by its place
 * in that list: the Nth code line is code N, spelled by `codeFor` in
 * src/lib/short-links.ts and `ShortLinks.codeFor` in the app. So the list only
 * ever grows at the end. A line is never moved or deleted, because every link
 * already shared would then open something else:
 *
 *   - a target that is gone stays, and opens nothing (or turn its line into
 *     `-`, which reads the same and says so);
 *   - a renamed setting is edited in place, old key to new key, so the links
 *     made for the old name land on the new one.
 *
 * Targets, in the order a fresh list was seeded (later ones are appended in
 * the same order, after everything already there):
 *
 *   r home and the home list's own screens   1-character codes
 *   r <pattern>      every screen SettingsRoutes.all lists without an {arg}
 *   k <kind>         addons, repo, addon, official, link; later community and
 *                    the kinds whose data follows the #
 *   r <pattern>      the screens that take an argument
 *   r <route>        every screen the settings index names, arguments filled
 *   s <route> <name> every row a <SettingsPath> chip in the docs links to
 *   s <route> <name> every other row of the settings index; a row on a screen
 *                    that takes an argument is keyed by its pattern
 *
 * Reads app/src/main/java/.../SettingsRoutes.kt, src/data/settings-links.json
 * and the docs' chips, so run it after extract_settings_links.sh. The
 * Settings links workflow does.
 */
import { readFileSync, readdirSync, statSync, writeFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { resolveSettingsLink } from '../src/lib/settings-links.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..', '..');
const LIST = 'app/src/main/link-codes.txt';
const read = (rel) => readFileSync(join(root, rel), 'utf8');

const HEADER = `# Short-link codes. https://wmkeyboard.app/<code> opens the Nth target below.
#
# Append only. Every code line keeps its place forever: moving or deleting one
# changes what links that were already shared open. A target that is gone
# stays (or becomes "-"); a renamed setting is edited in place, old key to new.
# Written by docs/scripts/extract-link-codes.mjs; read by ShortLinks.kt and
# docs/src/lib/short-links.ts. Lines starting with # are not codes.
#
#   r <route>            a screen; {arg} segments follow the code
#   s <route> <name>     one row on a screen, by its title's resource name
#   k <kind>             addons, repo, addon, official, link, community, theme,
#                        layout, snippets, settings (see short-links.ts)
#   -                    retired
`;

const KINDS = ['addons', 'repo', 'addon', 'official', 'link', 'community', 'theme', 'layout', 'snippets', 'settings'];

function kotlinStringList(source, name) {
	const start = source.indexOf(`val ${name}: List<String> = listOf(`);
	if (start < 0) throw new Error(`no "val ${name}" in source`);
	const end = source.indexOf('\n    )', start);
	return [...source.slice(start, end).matchAll(/"([^"]+)"/g)].map((m) => m[1]);
}

function* walk(dir) {
	for (const name of readdirSync(dir).sort()) {
		const full = join(dir, name);
		if (statSync(full).isDirectory()) yield* walk(full);
		else if (/\.mdx?$/.test(name)) yield full;
	}
}

/** The code lines of a list's text, comments dropped, in order. */
function codeLines(text) {
	return text.split('\n').filter((line) => line.length > 0 && !line.startsWith('#'));
}

function targets() {
	const patterns = kotlinStringList(read('app/src/main/java/com/wasimaster/wmkeyboard/app/SettingsRoutes.kt'), 'all');
	const rows = JSON.parse(read('docs/src/data/settings-links.json'));
	const out = [];
	const add = (key) => out.push(key);

	add('r home');
	for (const row of rows) if (row.screen && row.screens.length === 0 && !row.route.includes('{')) add(`r ${row.route}`);
	for (const p of patterns) if (!p.includes('{')) add(`r ${p}`);
	for (const kind of KINDS) add(`k ${kind}`);
	for (const p of patterns) if (p.includes('{')) add(`r ${p}`);
	for (const row of rows) if (row.screen && !row.route.includes('{')) add(`r ${row.route}`);

	// The rows the docs link to: every chip in the docs is then a short link
	// of at most three characters after the host.
	const chips = new Set();
	for (const file of walk(join(root, 'docs/src/content/docs'))) {
		for (const m of readFileSync(file, 'utf8').matchAll(/<SettingsPath\s+path="([^"]*)"/g)) chips.add(m[1]);
	}
	for (const path of [...chips].sort()) {
		const href = resolveSettingsLink(path)?.href;
		const m = href && /^wmkeyboard:\/\/settings\/([^?]+)\?setting=([a-z][a-z0-9_]*)$/.exec(href);
		if (m) add(`s ${m[1]} ${m[2]}`);
	}

	for (const row of rows) if (!row.screen) add(`s ${row.pattern ?? row.route} ${row.name}`);
	return out;
}

const KEY = /^(r [^ ]+|s [^ ]+ [a-z][a-z0-9_]{0,127}|k (addons|repo|addon|official|link|community|theme|layout|snippets|settings)|-)$/;

const path = join(root, LIST);
let existing = [];
try {
	existing = codeLines(readFileSync(path, 'utf8'));
} catch {
	// First run: the list starts empty.
}
const problems = [];
const seen = new Set();
for (const line of existing) {
	if (!KEY.test(line)) problems.push(`not a target: "${line}"`);
	if (line !== '-' && seen.has(line)) problems.push(`twice: "${line}"`);
	seen.add(line);
}

// Append only, checked against the committed copy when there is one.
try {
	const committed = codeLines(execFileSync('git', ['show', `HEAD:${LIST}`], { cwd: root, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }));
	if (existing.length < committed.length) problems.push(`${committed.length - existing.length} code line(s) deleted since HEAD`);
} catch {
	// Not committed yet.
}

const added = [];
for (const key of targets()) {
	if (seen.has(key)) continue;
	seen.add(key);
	added.push(key);
}

if (process.argv.includes('--check')) {
	if (added.length) problems.push(`${added.length} target(s) have no code yet, first "${added[0]}": run node scripts/extract-link-codes.mjs`);
	for (const p of problems) console.log(`FAIL  ${p}`);
	if (!problems.length) console.log(`ok    ${existing.length} codes, every target has one`);
	process.exit(problems.length ? 1 : 0);
}
if (problems.length) {
	for (const p of problems) console.log(`FAIL  ${p}`);
	process.exit(1);
}
const all = [...existing, ...added];
writeFileSync(path, HEADER + all.map((k) => `${k}\n`).join(''));
console.log(`${LIST}: ${all.length} codes, ${added.length} new`);
